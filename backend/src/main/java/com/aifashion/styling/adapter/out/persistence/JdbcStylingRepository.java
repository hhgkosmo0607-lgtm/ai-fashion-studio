package com.aifashion.styling.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.aifashion.platform.id.Ids;
import com.aifashion.styling.application.port.StylingRepository;
import com.aifashion.styling.domain.ModelSlot;
import com.aifashion.styling.domain.Outfit;
import com.aifashion.styling.domain.OutfitDraft;
import com.aifashion.styling.domain.OutfitItem;
import com.aifashion.styling.domain.OutfitStatus;
import com.aifashion.styling.domain.PaletteColor;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.StylingMode;
import com.aifashion.styling.domain.StylingRequest;
import com.aifashion.styling.domain.SuggestedItem;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcStylingRepository implements StylingRepository {

	private static final String COLUMNS = """
			id, lookbook_id, revision, mode, anchor_garment_id, anchor_analysis_id, include_wishlist, user_notes, status,
			is_active, notice, job_id, created_at, updated_at, version""";

	private final JdbcClient jdbc;
	private final JsonMapper json;

	JdbcStylingRepository(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	public void insert(StylingRequest request) {
		var s = request.snapshot();
		jdbc.sql("""
				INSERT INTO styling_requests (id, lookbook_id, revision, mode, anchor_garment_id, anchor_analysis_id,
				    include_wishlist, user_notes, status, is_active, notice, job_id, created_at, updated_at, version)
				VALUES (:id, :lookbookId, :revision, :mode, :anchor, :analysis, :wishlist, :notes, :status, :active, :notice,
				    :jobId, :createdAt, :updatedAt, 0)
				""").params(params(s)).update();
		saveOutfits(s);
	}

	@Override
	public void update(StylingRequest request) {
		var s = request.snapshot();
		int rows = jdbc.sql("""
				UPDATE styling_requests SET status = :status, is_active = :active, notice = :notice, job_id = :jobId,
				    updated_at = :updatedAt, version = version + 1
				WHERE id = :id AND version = :version
				""").params(params(s)).param("version", s.version()).update();
		if (rows != 1) {
			throw new OptimisticLockingFailureException("styling request " + s.id() + " was changed concurrently");
		}
		saveOutfits(s);
	}

	@Override
	public Optional<StylingRequest> findById(UUID id) {
		return load("WHERE id = :id", Map.of("id", id));
	}

	@Override
	public Optional<StylingRequest> active(UUID lookbookId) {
		return load("WHERE lookbook_id = :id AND is_active", Map.of("id", lookbookId));
	}

	@Override
	public int nextRevision(UUID lookbookId) {
		return jdbc.sql("SELECT COALESCE(MAX(revision), 0) + 1 FROM styling_requests WHERE lookbook_id = :id")
			.param("id", lookbookId)
			.query(Integer.class)
			.single();
	}

	private void saveOutfits(StylingRequest.Snapshot s) {
		Set<UUID> existing = Set.copyOf(jdbc.sql("SELECT id FROM outfits WHERE styling_request_id = :id")
			.param("id", s.id())
			.query(UUID.class)
			.list());
		for (Outfit o : s.outfits()) {
			OutfitDraft c = o.content();
			Map<String, Object> p = new HashMap<>();
			p.put("id", o.id());
			p.put("requestId", s.id());
			p.put("position", c.position());
			p.put("titleKo", c.titleKo());
			p.put("titleEn", c.titleEn());
			p.put("concept", c.concept());
			p.put("palette", json.writeValueAsString(c.palette()));
			p.put("rationale", c.rationale());
			p.put("modelSlot", c.modelSlot().name());
			p.put("status", o.status().name());
			p.put("revision", o.revision());
			p.put("stale", o.assetsStale());
			p.put("createdAt", ts(o.createdAt()));
			p.put("updatedAt", ts(o.updatedAt()));
			if (existing.contains(o.id())) {
				jdbc.sql("""
						UPDATE outfits SET title_ko = :titleKo, title_en = :titleEn, concept = :concept,
						    palette = CAST(:palette AS jsonb), rationale = :rationale, model_slot = :modelSlot, status = :status,
						    revision = :revision, assets_stale = :stale, updated_at = :updatedAt
						WHERE id = :id
						""").params(p).update();
			}
			else {
				jdbc.sql("""
						INSERT INTO outfits (id, styling_request_id, position, title_ko, title_en, concept, palette, rationale,
						    model_slot, status, revision, assets_stale, created_at, updated_at)
						VALUES (:id, :requestId, :position, :titleKo, :titleEn, :concept, CAST(:palette AS jsonb), :rationale,
						    :modelSlot, :status, :revision, :stale, :createdAt, :updatedAt)
						""").params(p).update();
			}
			// items belong to the outfit aggregate and have no identity of their own: replace them wholesale
			jdbc.sql("DELETE FROM outfit_items WHERE outfit_id = :id").param("id", o.id()).update();
			int order = 0;
			for (OutfitItem item : c.items()) {
				jdbc.sql("""
						INSERT INTO outfit_items (id, outfit_id, slot, sort_order, source, garment_id, suggestion, is_anchor)
						VALUES (:id, :outfitId, :slot, :order, :source, :garmentId, CAST(:suggestion AS jsonb), :anchor)
						""")
					.param("id", Ids.newId())
					.param("outfitId", o.id())
					.param("slot", item.slot().name())
					.param("order", order++)
					.param("source", item.fromWardrobe() ? "WARDROBE" : "SUGGESTED")
					.param("garmentId", item.garmentId())
					.param("suggestion", item.suggestion() == null ? null : json.writeValueAsString(item.suggestion()))
					.param("anchor", item.anchor())
					.update();
			}
		}
	}

	private Optional<StylingRequest> load(String where, Map<String, Object> params) {
		List<Row> rows = jdbc.sql("SELECT " + COLUMNS + " FROM styling_requests " + where).params(params).query(Row::of).list();
		if (rows.isEmpty()) {
			return Optional.empty();
		}
		Row r = rows.getFirst();
		Map<UUID, List<OutfitItem>> items = jdbc.sql("""
				SELECT i.outfit_id, i.slot, i.garment_id, i.suggestion::text AS suggestion, i.is_anchor
				FROM outfit_items i JOIN outfits o ON o.id = i.outfit_id
				WHERE o.styling_request_id = :id ORDER BY i.outfit_id, i.sort_order
				""").param("id", r.id()).query((rs, n) -> Map.entry(rs.getObject("outfit_id", UUID.class), item(rs))).list()
			.stream()
			.collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
		List<Outfit> outfits = new ArrayList<>(jdbc.sql("""
				SELECT id, position, title_ko, title_en, concept, palette::text AS palette, rationale, model_slot, status,
				    revision, assets_stale, created_at, updated_at
				FROM outfits WHERE styling_request_id = :id ORDER BY position
				""").param("id", r.id()).query((rs, n) -> {
			UUID id = rs.getObject("id", UUID.class);
			List<PaletteColor> palette = json.readValue(rs.getString("palette"), new TypeReference<List<PaletteColor>>() {
			});
			var draft = new OutfitDraft(rs.getInt("position"), rs.getString("title_ko"), rs.getString("title_en"),
					rs.getString("concept"), ModelSlot.valueOf(rs.getString("model_slot")), items.getOrDefault(id, List.of()),
					palette, rs.getString("rationale"));
			return Outfit.restore(id, draft, OutfitStatus.valueOf(rs.getString("status")), rs.getInt("revision"),
					rs.getBoolean("assets_stale"), instant(rs, "created_at"), instant(rs, "updated_at"));
		}).list());
		return Optional.of(StylingRequest.restore(new StylingRequest.Snapshot(r.id(), r.lookbookId(), r.revision(), r.mode(),
				r.anchor(), r.analysis(), r.wishlist(), r.notes(), r.status(), r.active(), r.notice(), r.jobId(),
				r.createdAt(), r.updatedAt(), r.version(), outfits)));
	}

	private OutfitItem item(ResultSet rs) throws SQLException {
		Slot slot = Slot.valueOf(rs.getString("slot"));
		UUID garmentId = rs.getObject("garment_id", UUID.class);
		if (garmentId != null) {
			return OutfitItem.wardrobe(slot, garmentId, rs.getBoolean("is_anchor"));
		}
		return OutfitItem.suggested(slot, json.readValue(rs.getString("suggestion"), SuggestedItem.class));
	}

	private static Map<String, Object> params(StylingRequest.Snapshot s) {
		Map<String, Object> p = new HashMap<>();
		p.put("id", s.id());
		p.put("lookbookId", s.lookbookId());
		p.put("revision", s.revision());
		p.put("mode", s.mode().name());
		p.put("anchor", s.anchorGarmentId());
		p.put("analysis", s.anchorAnalysisId());
		p.put("wishlist", s.includeWishlist());
		p.put("notes", s.userNotes());
		p.put("status", s.status().name());
		p.put("active", s.active());
		p.put("notice", s.notice());
		p.put("jobId", s.jobId());
		p.put("createdAt", ts(s.createdAt()));
		p.put("updatedAt", ts(s.updatedAt()));
		return p;
	}

	private static Instant instant(ResultSet rs, String c) throws SQLException {
		Timestamp t = rs.getTimestamp(c);
		return t == null ? null : t.toInstant();
	}

	private static Timestamp ts(Instant i) {
		return i == null ? null : Timestamp.from(i);
	}

	private record Row(UUID id, UUID lookbookId, int revision, StylingMode mode, UUID anchor, UUID analysis,
			boolean wishlist, String notes, StylingRequest.Status status, boolean active, String notice, UUID jobId,
			Instant createdAt, Instant updatedAt, int version) {

		static Row of(ResultSet rs, int n) throws SQLException {
			return new Row(rs.getObject("id", UUID.class), rs.getObject("lookbook_id", UUID.class), rs.getInt("revision"),
					StylingMode.valueOf(rs.getString("mode")), rs.getObject("anchor_garment_id", UUID.class),
					rs.getObject("anchor_analysis_id", UUID.class), rs.getBoolean("include_wishlist"),
					rs.getString("user_notes"), StylingRequest.Status.valueOf(rs.getString("status")),
					rs.getBoolean("is_active"), rs.getString("notice"), rs.getObject("job_id", UUID.class),
					instant(rs, "created_at"), instant(rs, "updated_at"), rs.getInt("version"));
		}

	}

}
