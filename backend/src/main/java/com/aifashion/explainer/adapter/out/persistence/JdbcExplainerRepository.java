package com.aifashion.explainer.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.application.port.ExplainerRepository;
import com.aifashion.explainer.domain.Decision;
import com.aifashion.explainer.domain.Explainer;
import com.aifashion.explainer.domain.ExplainerStatus;
import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.explainer.domain.VerificationReport;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** explainers table (V12): one row per piece; manuscript, report and decisions are JSON snapshots of domain records. */
@Repository
class JdbcExplainerRepository implements ExplainerRepository {

	private static final String COLUMNS = """
			id, garment_id, topic, status, manuscript::text AS manuscript, verification::text AS verification,
			verified_items::text AS verified_items, decisions::text AS decisions, failure, created_at, updated_at, version, photos""";

	private final JdbcClient jdbc;
	private final JsonMapper json;
	private final Clock clock;

	JdbcExplainerRepository(JdbcClient jdbc, JsonMapper json, Clock clock) {
		this.jdbc = jdbc;
		this.json = json;
		this.clock = clock;
	}

	@Override
	public void insert(Explainer explainer) {
		jdbc.sql("""
				INSERT INTO explainers (id, garment_id, topic, status, manuscript, manuscript_hash, verification, verified_items,
				    decisions, failure, created_at, updated_at, version, photos)
				VALUES (:id, :garmentId, :topic, :status, CAST(:manuscript AS jsonb), :hash, CAST(:verification AS jsonb),
				    CAST(:verifiedItems AS jsonb), CAST(:decisions AS jsonb), :failure, :createdAt, :updatedAt, 0, :photos)
				""").params(params(explainer.snapshot())).update();
	}

	@Override
	public void update(Explainer explainer) {
		var s = explainer.snapshot();
		int rows = jdbc.sql("""
				UPDATE explainers SET status = :status, manuscript = CAST(:manuscript AS jsonb), manuscript_hash = :hash,
				    verification = CAST(:verification AS jsonb), verified_items = CAST(:verifiedItems AS jsonb),
				    decisions = CAST(:decisions AS jsonb), failure = :failure, updated_at = :updatedAt, version = version + 1
				WHERE id = :id AND version = :version
				""").params(params(s)).param("version", s.version()).update();
		if (rows != 1) {
			throw new OptimisticLockingFailureException("explainer " + s.id() + " was changed concurrently");
		}
	}

	@Override
	public Optional<Explainer> findById(UUID id) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM explainers WHERE id = :id").param("id", id).query(this::map).optional();
	}

	@Override
	public List<Explainer> recent(int limit) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM explainers ORDER BY updated_at DESC LIMIT :limit")
			.param("limit", limit)
			.query(this::map)
			.list();
	}

	private Map<String, Object> params(Explainer.Snapshot s) {
		var p = new HashMap<String, Object>();
		p.put("id", s.id());
		p.put("garmentId", s.garmentId());
		p.put("topic", s.topic());
		p.put("status", s.status().name());
		p.put("manuscript", s.manuscript() == null ? null : json.writeValueAsString(s.manuscript()));
		p.put("hash", s.manuscript() == null ? null : s.manuscript().hash());
		p.put("verification", s.verification() == null ? null : json.writeValueAsString(s.verification()));
		p.put("verifiedItems", json.writeValueAsString(s.verifiedItems()));
		p.put("decisions", json.writeValueAsString(s.decisions()));
		p.put("failure", s.failure());
		p.put("createdAt", Timestamp.from(s.createdAt()));
		p.put("updatedAt", Timestamp.from(s.updatedAt()));
		p.put("photos", s.photos());
		return p;
	}

	private Explainer map(ResultSet rs, int n) throws SQLException {
		String manuscript = rs.getString("manuscript");
		String verification = rs.getString("verification");
		Map<String, String> verifiedItems = json.readValue(rs.getString("verified_items"), new TypeReference<Map<String, String>>() {
		});
		Map<String, Decision> decisions = json.readValue(rs.getString("decisions"), new TypeReference<Map<String, Decision>>() {
		});
		return Explainer.restore(new Explainer.Snapshot(rs.getObject("id", UUID.class), rs.getString("topic"),
				rs.getObject("garment_id", UUID.class), ExplainerStatus.valueOf(rs.getString("status")),
				manuscript == null ? null : json.readValue(manuscript, Manuscript.class),
				verification == null ? null : json.readValue(verification, VerificationReport.class), verifiedItems, decisions,
				rs.getString("failure"), rs.getInt("version"), instant(rs, "created_at"), instant(rs, "updated_at"),
				rs.getInt("photos")), clock);
	}

	private static Instant instant(ResultSet rs, String column) throws SQLException {
		Timestamp t = rs.getTimestamp(column);
		return t == null ? null : t.toInstant();
	}

}
