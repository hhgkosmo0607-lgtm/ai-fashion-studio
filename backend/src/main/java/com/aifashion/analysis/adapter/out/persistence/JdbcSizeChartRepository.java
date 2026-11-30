package com.aifashion.analysis.adapter.out.persistence;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.analysis.application.port.SizeChartRepository;
import com.aifashion.analysis.domain.SizeChart;
import com.aifashion.analysis.domain.SizeChartStatus;
import com.aifashion.analysis.domain.SizeRow;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** size_charts table (V9). Rows are JSON: [{"label": "M", "cm": {"LENGTH": 70.0}}]. */
@Repository
class JdbcSizeChartRepository implements SizeChartRepository {

	private static final String COLUMNS = """
			id, garment_id, source_image_id, status, rows::text AS rows, owned_size, warnings, ai_raw::text AS ai_raw,
			user_edited, model, prompt_version, job_id, error_code, created_at, updated_at, version""";

	private final JdbcClient jdbc;
	private final JsonMapper json;

	JdbcSizeChartRepository(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	public void insert(SizeChart chart) {
		jdbc.sql("""
				INSERT INTO size_charts (id, garment_id, source_image_id, status, rows, owned_size, warnings, ai_raw,
				    user_edited, model, prompt_version, job_id, error_code, created_at, updated_at, version)
				VALUES (:id, :garmentId, :sourceImageId, :status, CAST(:rows AS jsonb), :ownedSize, :warnings,
				    CAST(:aiRaw AS jsonb), :userEdited, :model, :promptVersion, :jobId, :errorCode, :createdAt, :updatedAt, 0)
				""").params(params(chart.snapshot())).update();
	}

	@Override
	public void update(SizeChart chart) {
		var s = chart.snapshot();
		int rows = jdbc.sql("""
				UPDATE size_charts SET status = :status, rows = CAST(:rows AS jsonb), owned_size = :ownedSize,
				    warnings = :warnings, ai_raw = CAST(:aiRaw AS jsonb), user_edited = :userEdited, model = :model,
				    prompt_version = :promptVersion, job_id = :jobId, error_code = :errorCode, updated_at = :updatedAt,
				    version = version + 1
				WHERE id = :id AND version = :version
				""").params(params(s)).param("version", s.version()).update();
		if (rows != 1) {
			throw new OptimisticLockingFailureException("size chart " + s.id() + " was changed concurrently");
		}
	}

	@Override
	public Optional<SizeChart> findById(UUID id) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM size_charts WHERE id = :id").param("id", id).query(this::map).optional();
	}

	@Override
	public Optional<SizeChart> latest(UUID garmentId) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM size_charts WHERE garment_id = :id ORDER BY created_at DESC, id DESC LIMIT 1")
			.param("id", garmentId)
			.query(this::map)
			.optional();
	}

	@Override
	public Optional<SizeChart> confirmed(UUID garmentId) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM size_charts WHERE garment_id = :id AND status = 'CONFIRMED'")
			.param("id", garmentId)
			.query(this::map)
			.optional();
	}

	private Map<String, Object> params(SizeChart.Snapshot s) {
		var p = new HashMap<String, Object>();
		p.put("id", s.id());
		p.put("garmentId", s.garmentId());
		p.put("sourceImageId", s.sourceImageId());
		p.put("status", s.status().name());
		p.put("rows", json.writeValueAsString(s.rows()));
		p.put("ownedSize", s.ownedSize());
		p.put("warnings", s.warnings().toArray(String[]::new));
		p.put("aiRaw", s.aiRaw());
		p.put("userEdited", s.userEdited());
		p.put("model", s.model());
		p.put("promptVersion", s.promptVersion());
		p.put("jobId", s.jobId());
		p.put("errorCode", s.errorCode());
		p.put("createdAt", Timestamp.from(s.createdAt()));
		p.put("updatedAt", Timestamp.from(s.updatedAt()));
		return p;
	}

	private SizeChart map(ResultSet rs, int n) throws SQLException {
		List<SizeRow> rows = json.readValue(rs.getString("rows"), new TypeReference<List<SizeRow>>() {
		});
		Array warnings = rs.getArray("warnings");
		return SizeChart.restore(new SizeChart.Snapshot(rs.getObject("id", UUID.class), rs.getObject("garment_id", UUID.class),
				rs.getObject("source_image_id", UUID.class), SizeChartStatus.valueOf(rs.getString("status")), rows,
				rs.getString("owned_size"), Arrays.asList((String[]) warnings.getArray()), rs.getString("ai_raw"),
				rs.getBoolean("user_edited"), rs.getString("model"), rs.getString("prompt_version"),
				rs.getObject("job_id", UUID.class), rs.getString("error_code"), instant(rs, "created_at"),
				instant(rs, "updated_at"), rs.getInt("version")));
	}

	private static Instant instant(ResultSet rs, String column) throws SQLException {
		Timestamp t = rs.getTimestamp(column);
		return t == null ? null : t.toInstant();
	}

}
