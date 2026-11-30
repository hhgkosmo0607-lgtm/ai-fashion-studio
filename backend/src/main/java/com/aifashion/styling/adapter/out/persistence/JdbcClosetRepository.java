package com.aifashion.styling.adapter.out.persistence;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.styling.application.port.ClosetRepository;
import com.aifashion.styling.domain.ClosetLook;
import com.aifashion.styling.domain.ClosetSet;
import com.aifashion.styling.domain.OutfitItem;
import com.aifashion.styling.domain.PaletteColor;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.SuggestedItem;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcClosetRepository implements ClosetRepository {

	private static final String COLUMNS = """
			id, kind, for_date, anchor_garment_id, user_notes, status, job_id, looks::text AS looks, notice, failure,
			created_at, updated_at, version""";

	/** The stored shape of a look: kept apart from the domain record so a rename there cannot break saved rows. */
	record StoredLook(String group, int position, String titleKo, String why, String withThis, List<StoredColor> palette,
			List<StoredItem> items, String rating) {
	}

	record StoredColor(String nameKo, String nameEn, String hex) {
	}

	record StoredItem(String slot, UUID garmentId, boolean anchor, SuggestedItem suggestion) {
	}

	private final JdbcClient jdbc;
	private final JsonMapper json;

	JdbcClosetRepository(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	public boolean insert(ClosetSet set) {
		var s = set.snapshot();
		// ON CONFLICT rather than catching the error: in Postgres a failed statement spoils the whole transaction
		int rows = jdbc.sql("""
				INSERT INTO closet_sets (id, kind, for_date, anchor_garment_id, user_notes, status, job_id, looks, notice,
				    failure, created_at, updated_at, version)
				VALUES (:id, :kind, :forDate, :anchor, :notes, :status, :jobId, CAST(:looks AS jsonb), :notice, :failure,
				    :createdAt, :updatedAt, 0)
				ON CONFLICT (kind, for_date) WHERE for_date IS NOT NULL DO NOTHING
				""").params(params(s)).update();
		return rows == 1;
	}

	@Override
	public void update(ClosetSet set) {
		var s = set.snapshot();
		int rows = jdbc.sql("""
				UPDATE closet_sets SET status = :status, job_id = :jobId, looks = CAST(:looks AS jsonb), notice = :notice,
				    failure = :failure, updated_at = :updatedAt, version = version + 1
				WHERE id = :id AND version = :version
				""").params(params(s)).param("version", s.version()).update();
		if (rows != 1) {
			throw new OptimisticLockingFailureException("closet set " + s.id() + " was changed concurrently");
		}
	}

	@Override
	public Optional<ClosetSet> findById(UUID id) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM closet_sets WHERE id = :id").param("id", id).query(this::map).optional();
	}

	@Override
	public Optional<ClosetSet> daily(ClosetSet.Kind kind, LocalDate day) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM closet_sets WHERE kind = :kind AND for_date = :day")
			.param("kind", kind.name())
			.param("day", Date.valueOf(day))
			.query(this::map)
			.optional();
	}

	@Override
	public List<ClosetSet> recent(ClosetSet.Kind kind, int limit) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM closet_sets WHERE kind = :kind ORDER BY created_at DESC LIMIT :limit")
			.param("kind", kind.name())
			.param("limit", limit)
			.query(this::map)
			.list();
	}

	@Override
	public void worn(LocalDate day, UUID setId, int position, List<UUID> garmentIds, Instant now) {
		jdbc.sql("""
				INSERT INTO closet_wear (worn_on, set_id, position, garment_ids, created_at)
				VALUES (:day, :setId, :position, CAST(:ids AS jsonb), :now)
				ON CONFLICT (worn_on) DO UPDATE SET set_id = EXCLUDED.set_id, position = EXCLUDED.position,
				    garment_ids = EXCLUDED.garment_ids, created_at = EXCLUDED.created_at
				""")
			.param("day", Date.valueOf(day))
			.param("setId", setId)
			.param("position", position)
			.param("ids", json.writeValueAsString(garmentIds))
			.param("now", Timestamp.from(now))
			.update();
	}

	@Override
	public Optional<Integer> wornPosition(LocalDate day, UUID setId) {
		if (day == null) {
			return Optional.empty();
		}
		return jdbc.sql("SELECT position FROM closet_wear WHERE worn_on = :day AND set_id = :setId")
			.param("day", Date.valueOf(day))
			.param("setId", setId)
			.query(Integer.class)
			.optional();
	}

	@Override
	public List<List<UUID>> wornSince(LocalDate since) {
		return jdbc.sql("SELECT garment_ids::text FROM closet_wear WHERE worn_on >= :since ORDER BY worn_on DESC")
			.param("since", Date.valueOf(since))
			.query((rs, n) -> json.readValue(rs.getString(1), new TypeReference<List<UUID>>() {
			}))
			.list();
	}

	@Override
	public List<WornDay> wornDays(LocalDate since) {
		return jdbc.sql("SELECT worn_on, garment_ids::text FROM closet_wear WHERE worn_on >= :since ORDER BY worn_on DESC")
			.param("since", Date.valueOf(since))
			.query((rs, n) -> new WornDay(rs.getDate(1).toLocalDate(),
					json.readValue(rs.getString(2), new TypeReference<List<UUID>>() {
					})))
			.list();
	}

	private Map<String, Object> params(ClosetSet.Snapshot s) {
		Map<String, Object> p = new HashMap<>();
		p.put("id", s.id());
		p.put("kind", s.kind().name());
		p.put("forDate", s.forDate() == null ? null : Date.valueOf(s.forDate()));
		p.put("anchor", s.anchorGarmentId());
		p.put("notes", s.userNotes());
		p.put("status", s.status().name());
		p.put("jobId", s.jobId());
		p.put("looks", json.writeValueAsString(s.looks().stream().map(JdbcClosetRepository::stored).toList()));
		p.put("notice", s.notice());
		p.put("failure", s.failure());
		p.put("createdAt", Timestamp.from(s.createdAt()));
		p.put("updatedAt", Timestamp.from(s.updatedAt()));
		return p;
	}

	private static StoredLook stored(ClosetLook l) {
		return new StoredLook(l.group().name(), l.position(), l.titleKo(), l.why(), l.withThis(),
				l.palette().stream().map(c -> new StoredColor(c.nameKo(), c.nameEn(), c.hex())).toList(),
				l.items().stream().map(i -> new StoredItem(i.slot().name(), i.garmentId(), i.anchor(), i.suggestion())).toList(),
				l.rating() == null ? null : l.rating().name());
	}

	private static ClosetLook look(StoredLook s) {
		return new ClosetLook(ClosetLook.Group.valueOf(s.group()), s.position(), s.titleKo(), s.why(), s.withThis(),
				s.palette() == null ? List.of() : s.palette().stream().map(c -> new PaletteColor(c.nameKo(), c.nameEn(), c.hex())).toList(),
				s.items().stream().map(i -> i.garmentId() != null ? OutfitItem.wardrobe(Slot.valueOf(i.slot()), i.garmentId(), i.anchor())
						: OutfitItem.suggested(Slot.valueOf(i.slot()), i.suggestion())).toList(),
				s.rating() == null ? null : ClosetLook.Rating.valueOf(s.rating()));
	}

	private ClosetSet map(ResultSet rs, int row) throws SQLException {
		List<StoredLook> looks = json.readValue(rs.getString("looks"), new TypeReference<List<StoredLook>>() {
		});
		Date forDate = rs.getDate("for_date");
		return ClosetSet.restore(new ClosetSet.Snapshot(rs.getObject("id", UUID.class), ClosetSet.Kind.valueOf(rs.getString("kind")),
				forDate == null ? null : forDate.toLocalDate(), rs.getObject("anchor_garment_id", UUID.class), rs.getString("user_notes"),
				ClosetSet.Status.valueOf(rs.getString("status")), rs.getObject("job_id", UUID.class),
				looks.stream().map(JdbcClosetRepository::look).toList(), rs.getString("notice"), rs.getString("failure"),
				rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant(), rs.getInt("version")));
	}

}
