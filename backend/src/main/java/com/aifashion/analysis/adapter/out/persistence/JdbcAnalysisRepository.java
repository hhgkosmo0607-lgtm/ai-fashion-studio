package com.aifashion.analysis.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.application.port.AnalysisRepository;
import com.aifashion.analysis.domain.AnalysisStatus;
import com.aifashion.analysis.domain.Detection;
import com.aifashion.analysis.domain.GarmentAnalysis;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAnalysisRepository implements AnalysisRepository {

	private static final String COLUMNS = """
			id, garment_id, source_image_id, analysis_version, status, attributes::text AS attributes,
			detection::text AS detection, ai_raw::text AS ai_raw, user_edited, provider, model, prompt_version, job_id,
			error_code, confirmed_at, created_at, updated_at, version""";

	private final JdbcClient jdbc;
	private final JsonMapper json;

	JdbcAnalysisRepository(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	public void insert(GarmentAnalysis analysis) {
		var s = analysis.snapshot();
		jdbc.sql("""
				INSERT INTO garment_analyses (id, garment_id, source_image_id, analysis_version, status, attributes,
				    detection, ai_raw, user_edited, provider, model, prompt_version, job_id, error_code, confirmed_at,
				    created_at, updated_at, version)
				VALUES (:id, :garmentId, :sourceImageId, :analysisVersion, :status, CAST(:attributes AS jsonb),
				    CAST(:detection AS jsonb), CAST(:aiRaw AS jsonb), :userEdited, :provider, :model, :promptVersion, :jobId,
				    :errorCode, :confirmedAt, :createdAt, :updatedAt, 0)
				""").params(params(s)).update();
	}

	@Override
	public void update(GarmentAnalysis analysis) {
		var s = analysis.snapshot();
		int rows = jdbc.sql("""
				UPDATE garment_analyses SET status = :status, attributes = CAST(:attributes AS jsonb),
				    detection = CAST(:detection AS jsonb), ai_raw = CAST(:aiRaw AS jsonb), user_edited = :userEdited,
				    provider = :provider, model = :model, prompt_version = :promptVersion, job_id = :jobId,
				    error_code = :errorCode, confirmed_at = :confirmedAt, updated_at = :updatedAt, version = version + 1
				WHERE id = :id AND version = :version
				""").params(params(s)).param("version", s.version()).update();
		if (rows != 1) {
			throw new OptimisticLockingFailureException("analysis " + s.id() + " was changed concurrently");
		}
	}

	@Override
	public Optional<GarmentAnalysis> findById(UUID id) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM garment_analyses WHERE id = :id").param("id", id).query(this::map).optional();
	}

	@Override
	public Optional<GarmentAnalysis> latest(UUID garmentId) {
		return jdbc.sql("SELECT " + COLUMNS
				+ " FROM garment_analyses WHERE garment_id = :id ORDER BY analysis_version DESC LIMIT 1")
			.param("id", garmentId)
			.query(this::map)
			.optional();
	}

	@Override
	public Optional<GarmentAnalysis> confirmed(UUID garmentId) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM garment_analyses WHERE garment_id = :id AND status = 'CONFIRMED'")
			.param("id", garmentId)
			.query(this::map)
			.optional();
	}

	@Override
	public int nextVersion(UUID garmentId) {
		return jdbc.sql("SELECT COALESCE(MAX(analysis_version), 0) + 1 FROM garment_analyses WHERE garment_id = :id")
			.param("id", garmentId)
			.query(Integer.class)
			.single();
	}

	private java.util.Map<String, Object> params(GarmentAnalysis.Snapshot s) {
		var p = new java.util.HashMap<String, Object>();
		p.put("id", s.id());
		p.put("garmentId", s.garmentId());
		p.put("sourceImageId", s.sourceImageId());
		p.put("analysisVersion", s.analysisVersion());
		p.put("status", s.status().name());
		p.put("attributes", s.attributes() == null ? null : json.writeValueAsString(s.attributes()));
		p.put("detection", s.detection() == null ? null : json.writeValueAsString(s.detection()));
		p.put("aiRaw", s.aiRaw());
		p.put("userEdited", s.userEdited());
		p.put("provider", s.provider());
		p.put("model", s.model());
		p.put("promptVersion", s.promptVersion());
		p.put("jobId", s.jobId());
		p.put("errorCode", s.errorCode());
		p.put("confirmedAt", ts(s.confirmedAt()));
		p.put("createdAt", ts(s.createdAt()));
		p.put("updatedAt", ts(s.updatedAt()));
		return p;
	}

	private GarmentAnalysis map(ResultSet rs, int n) throws SQLException {
		String attributes = rs.getString("attributes");
		String detection = rs.getString("detection");
		return GarmentAnalysis.restore(new GarmentAnalysis.Snapshot(rs.getObject("id", UUID.class),
				rs.getObject("garment_id", UUID.class), rs.getObject("source_image_id", UUID.class),
				rs.getInt("analysis_version"), AnalysisStatus.valueOf(rs.getString("status")),
				attributes == null ? null : json.readValue(attributes, GarmentAttributes.class),
				detection == null ? null : json.readValue(detection, Detection.class), rs.getString("ai_raw"),
				rs.getBoolean("user_edited"), rs.getString("provider"), rs.getString("model"),
				rs.getString("prompt_version"), rs.getObject("job_id", UUID.class), rs.getString("error_code"),
				instant(rs, "confirmed_at"), instant(rs, "created_at"), instant(rs, "updated_at"), rs.getInt("version")));
	}

	private static Instant instant(ResultSet rs, String column) throws SQLException {
		Timestamp t = rs.getTimestamp(column);
		return t == null ? null : t.toInstant();
	}

	private static Timestamp ts(Instant i) {
		return i == null ? null : Timestamp.from(i);
	}

}
