package com.aifashion.generation.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.generation.application.port.GenerationRepository;
import com.aifashion.generation.domain.AppearanceSpec;
import com.aifashion.generation.domain.AssetKind;
import com.aifashion.generation.domain.AssetStatus;
import com.aifashion.generation.domain.GeneratedAsset;
import com.aifashion.generation.domain.ModelProfile;
import com.aifashion.generation.domain.PromptSpec;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcGenerationRepository implements GenerationRepository {

	private static final String PROFILE_COLUMNS = """
			id, lookbook_id, slot, presentation, appearance_spec::text AS appearance, reference_asset_id, status, created_at,
			updated_at, version""";

	private static final String ASSET_COLUMNS = """
			id, lookbook_id, job_id, kind, outfit_id, outfit_revision, model_profile_id, asset_version, supersedes_id, status,
			is_stale, storage_key, sha256, width, height, prompt_spec::text AS prompt_spec, auto_verdict, auto_regenerated,
			created_at, updated_at""";

	private final JdbcClient jdbc;
	private final JsonMapper json;

	JdbcGenerationRepository(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	public void insert(ModelProfile p) {
		jdbc.sql("""
				INSERT INTO model_profiles (id, lookbook_id, slot, presentation, appearance_spec, reference_asset_id, status,
				    created_at, updated_at, version)
				VALUES (:id, :lookbookId, :slot, :presentation, CAST(:appearance AS jsonb), :ref, :status, :createdAt,
				    :updatedAt, 0)
				""").params(profileParams(p)).update();
	}

	@Override
	public void update(ModelProfile p) {
		int rows = jdbc.sql("""
				UPDATE model_profiles SET reference_asset_id = :ref, status = :status, updated_at = :updatedAt,
				    version = version + 1
				WHERE id = :id AND version = :version
				""").params(profileParams(p)).param("version", p.version()).update();
		if (rows != 1) {
			throw new OptimisticLockingFailureException("model profile " + p.id() + " was changed concurrently");
		}
	}

	@Override
	public Optional<ModelProfile> profile(UUID id) {
		return jdbc.sql("SELECT " + PROFILE_COLUMNS + " FROM model_profiles WHERE id = :id").param("id", id)
			.query(this::mapProfile).optional();
	}

	@Override
	public List<ModelProfile> profiles(UUID lookbookId) {
		return jdbc.sql("SELECT " + PROFILE_COLUMNS + " FROM model_profiles WHERE lookbook_id = :id ORDER BY slot")
			.param("id", lookbookId).query(this::mapProfile).list();
	}

	@Override
	public void insert(GeneratedAsset a) {
		jdbc.sql("""
				INSERT INTO generated_assets (id, lookbook_id, job_id, kind, outfit_id, outfit_revision, model_profile_id,
				    asset_version, supersedes_id, status, is_stale, storage_key, sha256, width, height, prompt_spec,
				    auto_verdict, auto_regenerated, created_at, updated_at)
				VALUES (:id, :lookbookId, :jobId, :kind, :outfitId, :outfitRevision, :profileId, :assetVersion, :supersedes,
				    :status, :stale, :key, :sha, :width, :height, CAST(:prompt AS jsonb), :verdict, :autoRegen, :createdAt,
				    :updatedAt)
				""").params(assetParams(a)).update();
	}

	@Override
	public void update(GeneratedAsset a) {
		jdbc.sql("""
				UPDATE generated_assets SET status = :status, is_stale = :stale, auto_verdict = :verdict,
				    auto_regenerated = :autoRegen, updated_at = :updatedAt
				WHERE id = :id
				""").params(assetParams(a)).update();
	}

	@Override
	public Optional<GeneratedAsset> asset(UUID id) {
		return jdbc.sql("SELECT " + ASSET_COLUMNS + " FROM generated_assets WHERE id = :id").param("id", id)
			.query(this::mapAsset).optional();
	}

	@Override
	public List<GeneratedAsset> assets(UUID lookbookId) {
		return jdbc.sql("SELECT " + ASSET_COLUMNS + " FROM generated_assets WHERE lookbook_id = :id ORDER BY created_at")
			.param("id", lookbookId).query(this::mapAsset).list();
	}

	private Map<String, Object> profileParams(ModelProfile p) {
		Map<String, Object> m = new HashMap<>();
		m.put("id", p.id());
		m.put("lookbookId", p.lookbookId());
		m.put("slot", p.slot().name());
		m.put("presentation", p.appearance().presentation().name());
		m.put("appearance", json.writeValueAsString(p.appearance()));
		m.put("ref", p.referenceAssetId());
		m.put("status", p.status().name());
		m.put("createdAt", ts(p.createdAt()));
		m.put("updatedAt", ts(p.updatedAt()));
		return m;
	}

	private Map<String, Object> assetParams(GeneratedAsset a) {
		Map<String, Object> m = new HashMap<>();
		m.put("id", a.id());
		m.put("lookbookId", a.lookbookId());
		m.put("jobId", a.jobId());
		m.put("kind", a.kind().name());
		m.put("outfitId", a.outfitId());
		m.put("outfitRevision", a.outfitRevision());
		m.put("profileId", a.modelProfileId());
		m.put("assetVersion", a.assetVersion());
		m.put("supersedes", a.supersedesId());
		m.put("status", a.status().name());
		m.put("stale", a.stale());
		m.put("key", a.storageKey());
		m.put("sha", a.sha256());
		m.put("width", a.width());
		m.put("height", a.height());
		m.put("prompt", json.writeValueAsString(a.promptSpec()));
		m.put("verdict", a.autoVerdict() == null ? null : a.autoVerdict().name());
		m.put("autoRegen", a.autoRegenerated());
		m.put("createdAt", ts(a.createdAt()));
		m.put("updatedAt", ts(a.updatedAt()));
		return m;
	}

	private ModelProfile mapProfile(ResultSet rs, int n) throws SQLException {
		return ModelProfile.restore(rs.getObject("id", UUID.class), rs.getObject("lookbook_id", UUID.class),
				ModelProfile.Slot.valueOf(rs.getString("slot")), json.readValue(rs.getString("appearance"), AppearanceSpec.class),
				ModelProfile.Status.valueOf(rs.getString("status")), rs.getObject("reference_asset_id", UUID.class),
				instant(rs, "created_at"), instant(rs, "updated_at"), rs.getInt("version"));
	}

	private GeneratedAsset mapAsset(ResultSet rs, int n) throws SQLException {
		String verdict = rs.getString("auto_verdict");
		return new GeneratedAsset(rs.getObject("id", UUID.class), rs.getObject("lookbook_id", UUID.class),
				rs.getObject("job_id", UUID.class), AssetKind.valueOf(rs.getString("kind")), rs.getObject("outfit_id", UUID.class),
				(Integer) rs.getObject("outfit_revision"), rs.getObject("model_profile_id", UUID.class),
				rs.getInt("asset_version"), rs.getObject("supersedes_id", UUID.class), rs.getString("storage_key"),
				rs.getString("sha256"), rs.getInt("width"), rs.getInt("height"),
				json.readValue(rs.getString("prompt_spec"), PromptSpec.class), AssetStatus.valueOf(rs.getString("status")),
				rs.getBoolean("is_stale"), verdict == null ? null : GeneratedAsset.AutoVerdict.valueOf(verdict),
				rs.getBoolean("auto_regenerated"), instant(rs, "created_at"), instant(rs, "updated_at"));
	}

	private static Instant instant(ResultSet rs, String c) throws SQLException {
		Timestamp t = rs.getTimestamp(c);
		return t == null ? null : t.toInstant();
	}

	private static Timestamp ts(Instant i) {
		return i == null ? null : Timestamp.from(i);
	}

}
