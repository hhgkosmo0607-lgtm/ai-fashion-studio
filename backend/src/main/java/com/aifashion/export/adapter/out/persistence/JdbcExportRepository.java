package com.aifashion.export.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.export.application.port.ExportRepository;
import com.aifashion.export.domain.MediaExport;
import com.aifashion.export.domain.ExportOwner;
import com.aifashion.export.domain.Slide;
import com.aifashion.export.domain.SlideFormat;
import com.aifashion.export.domain.SlideType;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcExportRepository implements ExportRepository {

	private static final String SLIDE_COLUMNS = """
			id, lookbook_id, explainer_id, format, position, slide_type, template_key, outfit_id, asset_id, crop_x, crop_y,
			content::text AS content, content_revision, created_at, updated_at""";

	private static final String EXPORT_COLUMNS = """
			id, lookbook_id, explainer_id, kind, status, job_id, input_hash, files::text AS files, probe::text AS probe, error, created_at,
			updated_at""";

	private final JdbcClient jdbc;
	private final JsonMapper json;

	JdbcExportRepository(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	public void replaceSlides(UUID lookbookId, List<Slide> slides) {
		replaceSlides(ExportOwner.lookbook(lookbookId), slides);
	}

	@Override
	public void replaceSlides(ExportOwner owner, List<Slide> slides) {
		jdbc.sql("DELETE FROM lookbook_slides WHERE " + ownerColumn(owner) + " = :id").param("id", owner.id()).update();
		for (Slide s : slides) {
			jdbc.sql("""
					INSERT INTO lookbook_slides (id, lookbook_id, explainer_id, format, position, slide_type, template_key, outfit_id,
					    asset_id, crop_x, crop_y, content, content_revision, created_at, updated_at)
					VALUES (:id, :lookbookId, :explainerId, :format, :position, :type, :template, :outfitId, :assetId, :cropX, :cropY,
					    CAST(:content AS jsonb), :revision, :createdAt, :updatedAt)
					""").params(slideParams(s)).update();
		}
	}

	@Override
	public void update(Slide s) {
		jdbc.sql("""
				UPDATE lookbook_slides SET crop_x = :cropX, crop_y = :cropY, content = CAST(:content AS jsonb),
				    content_revision = :revision, updated_at = :updatedAt
				WHERE id = :id
				""").params(slideParams(s)).update();
	}

	@Override
	public Optional<Slide> slide(UUID id) {
		return jdbc.sql("SELECT " + SLIDE_COLUMNS + " FROM lookbook_slides WHERE id = :id").param("id", id)
			.query(this::mapSlide).optional();
	}

	@Override
	public List<Slide> slides(UUID lookbookId) {
		return slides(ExportOwner.lookbook(lookbookId));
	}

	@Override
	public List<Slide> slides(ExportOwner owner) {
		return jdbc.sql("SELECT " + SLIDE_COLUMNS + " FROM lookbook_slides WHERE " + ownerColumn(owner) + " = :id ORDER BY format, position")
			.param("id", owner.id()).query(this::mapSlide).list();
	}

	@Override
	public void insert(MediaExport e) {
		jdbc.sql("""
				INSERT INTO media_exports (id, lookbook_id, explainer_id, kind, status, job_id, input_hash, files, probe, error, created_at,
				    updated_at)
				VALUES (:id, :lookbookId, :explainerId, :kind, :status, :jobId, :hash, CAST(:files AS jsonb), CAST(:probe AS jsonb), :error,
				    :createdAt, :updatedAt)
				""").params(exportParams(e)).update();
	}

	@Override
	public void update(MediaExport e) {
		jdbc.sql("""
				UPDATE media_exports SET status = :status, job_id = :jobId, files = CAST(:files AS jsonb),
				    probe = CAST(:probe AS jsonb), error = :error, updated_at = :updatedAt
				WHERE id = :id
				""").params(exportParams(e)).update();
	}

	@Override
	public Optional<MediaExport> export(UUID id) {
		return jdbc.sql("SELECT " + EXPORT_COLUMNS + " FROM media_exports WHERE id = :id").param("id", id)
			.query(this::mapExport).optional();
	}

	@Override
	public List<MediaExport> exports(UUID lookbookId) {
		return exports(ExportOwner.lookbook(lookbookId));
	}

	@Override
	public List<MediaExport> exports(ExportOwner owner) {
		return jdbc.sql("SELECT " + EXPORT_COLUMNS + " FROM media_exports WHERE " + ownerColumn(owner) + " = :id ORDER BY created_at DESC")
			.param("id", owner.id()).query(this::mapExport).list();
	}

	private static String ownerColumn(ExportOwner owner) {
		return owner.kind() == ExportOwner.Kind.LOOKBOOK ? "lookbook_id" : "explainer_id";
	}

	private Map<String, Object> slideParams(Slide s) {
		Map<String, Object> m = new HashMap<>();
		m.put("id", s.id());
		m.put("lookbookId", s.lookbookId());
		m.put("explainerId", s.owner().kind() == ExportOwner.Kind.EXPLAINER ? s.owner().id() : null);
		m.put("format", s.format().name());
		m.put("position", s.position());
		m.put("type", s.type().name());
		m.put("template", s.templateKey());
		m.put("outfitId", s.outfitId());
		m.put("assetId", s.assetId());
		m.put("cropX", s.cropX());
		m.put("cropY", s.cropY());
		m.put("content", json.writeValueAsString(s.content()));
		m.put("revision", s.contentRevision());
		m.put("createdAt", ts(s.createdAt()));
		m.put("updatedAt", ts(s.updatedAt()));
		return m;
	}

	private Map<String, Object> exportParams(MediaExport e) {
		Map<String, Object> m = new HashMap<>();
		m.put("id", e.id());
		m.put("lookbookId", e.lookbookId());
		m.put("explainerId", e.owner().kind() == ExportOwner.Kind.EXPLAINER ? e.owner().id() : null);
		m.put("kind", e.kind().name());
		m.put("status", e.status().name());
		m.put("jobId", e.jobId());
		m.put("hash", e.inputHash());
		m.put("files", json.writeValueAsString(e.files()));
		m.put("probe", json.writeValueAsString(e.checks()));
		m.put("error", e.error());
		m.put("createdAt", ts(e.createdAt()));
		m.put("updatedAt", ts(e.updatedAt()));
		return m;
	}

	private Slide mapSlide(ResultSet rs, int n) throws SQLException {
		return new Slide(rs.getObject("id", UUID.class), owner(rs),
				SlideFormat.valueOf(rs.getString("format")), rs.getInt("position"), SlideType.valueOf(rs.getString("slide_type")),
				rs.getString("template_key"), rs.getObject("outfit_id", UUID.class), rs.getObject("asset_id", UUID.class),
				rs.getDouble("crop_x"), rs.getDouble("crop_y"),
				json.readValue(rs.getString("content"), new TypeReference<Map<String, Object>>() {
				}), rs.getInt("content_revision"), instant(rs, "created_at"), instant(rs, "updated_at"));
	}

	private MediaExport mapExport(ResultSet rs, int n) throws SQLException {
		return new MediaExport(rs.getObject("id", UUID.class), owner(rs),
				MediaExport.Kind.valueOf(rs.getString("kind")), rs.getString("input_hash"),
				MediaExport.Status.valueOf(rs.getString("status")), rs.getObject("job_id", UUID.class),
				json.readValue(rs.getString("files"), new TypeReference<List<MediaExport.File>>() {
				}), json.readValue(rs.getString("probe"), new TypeReference<Map<String, Object>>() {
				}), rs.getString("error"), instant(rs, "created_at"), instant(rs, "updated_at"));
	}

	private static ExportOwner owner(ResultSet rs) throws SQLException {
		UUID explainerId = rs.getObject("explainer_id", UUID.class);
		return explainerId == null ? ExportOwner.lookbook(rs.getObject("lookbook_id", UUID.class))
				: ExportOwner.explainer(explainerId);
	}

	private static Instant instant(ResultSet rs, String c) throws SQLException {
		Timestamp t = rs.getTimestamp(c);
		return t == null ? null : t.toInstant();
	}

	private static Timestamp ts(Instant i) {
		return i == null ? null : Timestamp.from(i);
	}

}
