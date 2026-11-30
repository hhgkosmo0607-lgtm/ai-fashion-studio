package com.aifashion.lookbook.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.lookbook.api.GenderMode;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.StylePreset;
import com.aifashion.lookbook.application.port.LookbookRepository;
import com.aifashion.lookbook.domain.Lookbook;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcLookbookRepository implements LookbookRepository {

	private static final String COLUMNS = """
			id, title, anchor_garment_id, status, style_preset, gender_mode, ai_disclosure, archived_at, created_at,
			updated_at, version""";

	private final JdbcClient jdbc;

	JdbcLookbookRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void insert(Lookbook lookbook) {
		jdbc.sql("""
				INSERT INTO lookbooks (id, title, anchor_garment_id, status, style_preset, gender_mode, ai_disclosure,
				    archived_at, created_at, updated_at, version)
				VALUES (:id, :title, :anchor, :status, :preset, :gender, :disclosure, :archivedAt, :createdAt, :updatedAt, 0)
				""").params(params(lookbook.snapshot())).update();
	}

	@Override
	public void update(Lookbook lookbook) {
		var s = lookbook.snapshot();
		int rows = jdbc.sql("""
				UPDATE lookbooks SET title = :title, status = :status, style_preset = :preset, gender_mode = :gender,
				    ai_disclosure = :disclosure, archived_at = :archivedAt, updated_at = :updatedAt, version = version + 1
				WHERE id = :id AND version = :version
				""").params(params(s)).param("version", s.version()).update();
		if (rows != 1) {
			throw new OptimisticLockingFailureException("lookbook " + s.id() + " was changed concurrently");
		}
	}

	@Override
	public Optional<Lookbook> findById(UUID id) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM lookbooks WHERE id = :id").param("id", id).query(this::map).optional();
	}

	@Override
	public List<Lookbook> recent(int limit) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM lookbooks WHERE archived_at IS NULL ORDER BY created_at DESC LIMIT :limit")
			.param("limit", limit)
			.query(this::map)
			.list();
	}

	private static Map<String, Object> params(Lookbook.Snapshot s) {
		Map<String, Object> p = new HashMap<>();
		p.put("id", s.id());
		p.put("title", s.title());
		p.put("anchor", s.anchorGarmentId());
		p.put("status", s.status().name());
		p.put("preset", s.stylePreset().name());
		p.put("gender", s.genderMode().name());
		p.put("disclosure", s.aiDisclosure());
		p.put("archivedAt", ts(s.archivedAt()));
		p.put("createdAt", ts(s.createdAt()));
		p.put("updatedAt", ts(s.updatedAt()));
		return p;
	}

	private Lookbook map(ResultSet rs, int n) throws SQLException {
		return Lookbook.restore(new Lookbook.Snapshot(rs.getObject("id", UUID.class), rs.getString("title"),
				rs.getObject("anchor_garment_id", UUID.class), LookbookStatus.valueOf(rs.getString("status")),
				StylePreset.valueOf(rs.getString("style_preset")), GenderMode.valueOf(rs.getString("gender_mode")),
				rs.getBoolean("ai_disclosure"), instant(rs, "archived_at"), instant(rs, "created_at"),
				instant(rs, "updated_at"), rs.getInt("version")));
	}

	private static Instant instant(ResultSet rs, String c) throws SQLException {
		Timestamp t = rs.getTimestamp(c);
		return t == null ? null : t.toInstant();
	}

	private static Timestamp ts(Instant i) {
		return i == null ? null : Timestamp.from(i);
	}

}
