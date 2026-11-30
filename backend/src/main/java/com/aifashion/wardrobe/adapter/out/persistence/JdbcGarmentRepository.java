package com.aifashion.wardrobe.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.aifashion.wardrobe.api.GarmentCategory;
import com.aifashion.wardrobe.api.GarmentStatus;
import com.aifashion.wardrobe.api.OwnershipStatus;
import com.aifashion.wardrobe.application.port.GarmentRepository;
import com.aifashion.wardrobe.domain.CropBox;
import com.aifashion.wardrobe.domain.Garment;
import com.aifashion.wardrobe.domain.GarmentImage;
import com.aifashion.wardrobe.domain.ImageKind;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcGarmentRepository implements GarmentRepository {

	private static final String GARMENT_COLUMNS = """
			id, display_name, ownership, category, status, source_note, archived_at, created_at, updated_at, version""";

	private final JdbcClient jdbc;

	JdbcGarmentRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void insert(Garment garment) {
		var s = garment.snapshot();
		jdbc.sql("""
				INSERT INTO garments (id, display_name, ownership, category, status, source_note, archived_at, created_at,
				    updated_at, version)
				VALUES (:id, :name, :ownership, :category, :status, :note, :archivedAt, :createdAt, :updatedAt, 0)
				""")
			.param("id", s.id())
			.param("name", s.displayName())
			.param("ownership", s.ownership().name())
			.param("category", s.category() == null ? null : s.category().name())
			.param("status", s.status().name())
			.param("note", s.sourceNote())
			.param("archivedAt", ts(s.archivedAt()))
			.param("createdAt", ts(s.createdAt()))
			.param("updatedAt", ts(s.updatedAt()))
			.update();
		insertImages(s.id(), s.images(), s.updatedAt());
	}

	@Override
	public void update(Garment garment) {
		var s = garment.snapshot();
		int rows = jdbc.sql("""
				UPDATE garments SET display_name = :name, ownership = :ownership, category = :category, status = :status,
				    source_note = :note, archived_at = :archivedAt, updated_at = :updatedAt, version = version + 1
				WHERE id = :id AND version = :version
				""")
			.param("name", s.displayName())
			.param("ownership", s.ownership().name())
			.param("category", s.category() == null ? null : s.category().name())
			.param("status", s.status().name())
			.param("note", s.sourceNote())
			.param("archivedAt", ts(s.archivedAt()))
			.param("updatedAt", ts(s.updatedAt()))
			.param("id", s.id())
			.param("version", s.version())
			.update();
		if (rows != 1) {
			throw new OptimisticLockingFailureException("garment " + s.id() + " was changed concurrently");
		}
		Set<UUID> stored = Set.copyOf(jdbc.sql("SELECT id FROM garment_images WHERE garment_id = :id")
			.param("id", s.id())
			.query(UUID.class)
			.list());
		// clear the old primary first so the one-primary unique index never sees two
		jdbc.sql("UPDATE garment_images SET is_primary = false WHERE garment_id = :id").param("id", s.id()).update();
		insertImages(s.id(), s.images().stream().filter(i -> !stored.contains(i.id())).toList(), s.updatedAt());
		UUID primary = garment.primaryImage().id();
		jdbc.sql("UPDATE garment_images SET is_primary = true WHERE id = :id").param("id", primary).update();
	}

	@Override
	public Optional<Garment> findById(UUID id) {
		return load("WHERE id = :id", Map.of("id", id)).stream().findFirst();
	}

	@Override
	public Optional<Garment> findByImageId(UUID imageId) {
		return jdbc.sql("SELECT garment_id FROM garment_images WHERE id = :id")
			.param("id", imageId)
			.query(UUID.class)
			.optional()
			.flatMap(this::findById);
	}

	@Override
	public Optional<UUID> findGarmentIdByOriginalSha256(String sha256) {
		return jdbc.sql("SELECT garment_id FROM garment_images WHERE kind = 'ORIGINAL' AND sha256 = :sha LIMIT 1")
			.param("sha", sha256)
			.query(UUID.class)
			.optional();
	}

	@Override
	public List<Garment> list(Filter filter) {
		List<String> where = new ArrayList<>();
		Map<String, Object> params = new LinkedHashMap<>();
		if (filter.status() != null) {
			where.add("status = :status");
			params.put("status", filter.status().name());
		}
		else if (!filter.includeArchived()) {
			where.add("status <> 'ARCHIVED'");
		}
		if (filter.ownership() != null) {
			where.add("ownership = :ownership");
			params.put("ownership", filter.ownership().name());
		}
		if (filter.category() != null) {
			where.add("category = :category");
			params.put("category", filter.category().name());
		}
		String clause = where.isEmpty() ? "" : "WHERE " + String.join(" AND ", where);
		return load(clause + " ORDER BY created_at DESC", params);
	}

	private List<Garment> load(String clause, Map<String, Object> params) {
		var rows = jdbc.sql("SELECT " + GARMENT_COLUMNS + " FROM garments " + clause).params(params).query(GarmentRow::of).list();
		if (rows.isEmpty()) {
			return List.of();
		}
		Map<UUID, List<GarmentImage>> images = jdbc.sql("""
				SELECT id, garment_id, kind, image_version, parent_image_id, storage_key, sha256, mime, width, height, bytes,
				    crop_box ->> 'x0' AS x0, crop_box ->> 'y0' AS y0, crop_box ->> 'x1' AS x1, crop_box ->> 'y1' AS y1, is_primary
				FROM garment_images WHERE garment_id IN (:ids) ORDER BY image_version
				""")
			.param("ids", rows.stream().map(GarmentRow::id).toList())
			.query((rs, n) -> Map.entry(rs.getObject("garment_id", UUID.class), image(rs)))
			.list()
			.stream()
			.collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
		return rows.stream().map(r -> r.toGarment(images.getOrDefault(r.id(), List.of()))).toList();
	}

	private void insertImages(UUID garmentId, List<GarmentImage> images, Instant now) {
		for (GarmentImage i : images) {
			CropBox box = i.cropBox();
			jdbc.sql("""
					INSERT INTO garment_images (id, garment_id, kind, image_version, parent_image_id, storage_key, sha256,
					    mime, width, height, bytes, crop_box, is_primary, created_at)
					VALUES (:id, :garmentId, :kind, :version, :parentId, :key, :sha, :mime, :width, :height, :bytes,
					    CAST(:cropBox AS jsonb), :primary, :createdAt)
					""")
				.param("id", i.id())
				.param("garmentId", garmentId)
				.param("kind", i.kind().name())
				.param("version", i.version())
				.param("parentId", i.parentId())
				.param("key", i.storageKey())
				.param("sha", i.sha256())
				.param("mime", i.mime())
				.param("width", i.width())
				.param("height", i.height())
				.param("bytes", i.bytes())
				.param("cropBox", box == null ? null
						: "{\"x0\":%s,\"y0\":%s,\"x1\":%s,\"y1\":%s}".formatted(box.x0(), box.y0(), box.x1(), box.y1()))
				.param("primary", i.primary())
				.param("createdAt", ts(now))
				.update();
		}
	}

	private static GarmentImage image(ResultSet rs) throws SQLException {
		String x0 = rs.getString("x0");
		CropBox box = x0 == null ? null
				: new CropBox(Double.parseDouble(x0), Double.parseDouble(rs.getString("y0")),
						Double.parseDouble(rs.getString("x1")), Double.parseDouble(rs.getString("y1")));
		return new GarmentImage(rs.getObject("id", UUID.class), ImageKind.valueOf(rs.getString("kind")),
				rs.getInt("image_version"), rs.getObject("parent_image_id", UUID.class), rs.getString("storage_key"),
				rs.getString("sha256"), rs.getString("mime"), rs.getInt("width"), rs.getInt("height"), rs.getLong("bytes"),
				box, rs.getBoolean("is_primary"));
	}

	private static Timestamp ts(Instant instant) {
		return instant == null ? null : Timestamp.from(instant);
	}

	private record GarmentRow(UUID id, String name, String ownership, String category, String status, String note,
			Instant archivedAt, Instant createdAt, Instant updatedAt, int version) {

		static GarmentRow of(ResultSet rs, int n) throws SQLException {
			return new GarmentRow(rs.getObject("id", UUID.class), rs.getString("display_name"), rs.getString("ownership"),
					rs.getString("category"), rs.getString("status"), rs.getString("source_note"),
					instant(rs.getTimestamp("archived_at")), instant(rs.getTimestamp("created_at")),
					instant(rs.getTimestamp("updated_at")), rs.getInt("version"));
		}

		private static Instant instant(Timestamp t) {
			return t == null ? null : t.toInstant();
		}

		Garment toGarment(List<GarmentImage> images) {
			return Garment.restore(new Garment.Snapshot(id, name, OwnershipStatus.valueOf(ownership),
					category == null ? null : GarmentCategory.valueOf(category), GarmentStatus.valueOf(status), note,
					archivedAt, createdAt, updatedAt, version, images));
		}

	}

}
