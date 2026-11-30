package com.aifashion.messenger.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.messenger.application.port.BotSessionRepository;
import com.aifashion.messenger.domain.BotSession;
import com.aifashion.messenger.domain.BotSession.DeliveredPart;
import com.aifashion.messenger.domain.Mode;
import com.aifashion.messenger.domain.Stage;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Persists bot checkpoints with optimistic locking. */
@Repository
class JdbcBotSessionRepository implements BotSessionRepository {

	private static final String COLUMNS = "id, chat_id, lookbook_id, garment_id, mode, stage, notes, last_notice, pending_question, analysis_retries, final_approved, delivered_parts, failure, created_at, updated_at, version";
	private final JdbcClient jdbc;

	JdbcBotSessionRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void insert(BotSession s) {
		jdbc.sql("""
				INSERT INTO bot_sessions (id, chat_id, lookbook_id, garment_id, mode, stage, notes, last_notice,
				pending_question, analysis_retries, final_approved, delivered_parts, failure, created_at, updated_at, version)
				VALUES (:id, :chatId, :lookbookId, :garmentId, :mode, :stage, :notes, :notice,
				:question, :retries, :approved, :parts, :failure, :created, :updated, :version)
				""").param("id", s.id()).param("chatId", s.chatId()).param("lookbookId", s.lookbookId())
				.param("garmentId", s.garmentId()).param("mode", s.mode().name()).param("stage", s.stage().name())
				.param("notes", s.notes()).param("notice", s.lastNotice()).param("question", s.pendingQuestion())
				.param("retries", s.analysisRetries()).param("approved", s.finalApproved())
				.param("parts", parts(s)).param("failure", s.failure())
				.param("created", Timestamp.from(s.createdAt())).param("updated", Timestamp.from(s.updatedAt()))
				.param("version", s.version()).update();
	}

	@Override
	public void update(BotSession s) {
		int rows = jdbc.sql("""
				UPDATE bot_sessions SET stage=:stage, last_notice=:notice, pending_question=:question,
				analysis_retries=:retries, final_approved=:approved, delivered_parts=:parts,
				failure=:failure, updated_at=:updated, version=version+1
				WHERE id=:id AND version=:version
				""").param("stage", s.stage().name()).param("notice", s.lastNotice())
				.param("question", s.pendingQuestion()).param("retries", s.analysisRetries())
				.param("approved", s.finalApproved()).param("parts", parts(s))
				.param("failure", s.failure()).param("updated", Timestamp.from(s.updatedAt()))
				.param("id", s.id()).param("version", s.version()).update();
		if (rows != 1) {
			throw new OptimisticLockingFailureException("bot session changed concurrently");
		}
		s.incrementVersion();
	}

	@Override
	public List<BotSession> active() {
		return jdbc.sql("SELECT " + COLUMNS + " FROM bot_sessions WHERE stage NOT IN ('DELIVERED','FAILED','CANCELLED') ORDER BY created_at")
				.query(this::map).list();
	}

	@Override
	public Optional<BotSession> activeForChat(long chatId) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM bot_sessions WHERE chat_id=:chatId AND stage NOT IN ('DELIVERED','FAILED','CANCELLED')")
				.param("chatId", chatId).query(this::map).optional();
	}

	@Override
	public Mode mode(long chatId) {
		return jdbc.sql("SELECT default_mode FROM bot_chats WHERE chat_id=:id").param("id", chatId)
				.query(String.class).optional().map(Mode::valueOf).orElse(Mode.AUTO);
	}

	@Override
	public void mode(long chatId, Mode mode) {
		jdbc.sql("INSERT INTO bot_chats (chat_id, default_mode) VALUES (:id, :mode) ON CONFLICT (chat_id) DO UPDATE SET default_mode=:mode")
				.param("id", chatId).param("mode", mode.name()).update();
	}

	@Override
	public long offset() {
		return jdbc.sql("SELECT value FROM bot_state WHERE key='telegram_offset'").query(String.class).optional()
				.map(Long::parseLong).orElse(0L);
	}

	@Override
	public void offset(long value) {
		jdbc.sql("INSERT INTO bot_state (key, value) VALUES ('telegram_offset', :value) ON CONFLICT (key) DO UPDATE SET value=:value")
				.param("value", Long.toString(value)).update();
	}

	private BotSession map(ResultSet rs, int row) throws SQLException {
		return new BotSession(rs.getObject("id", UUID.class), rs.getLong("chat_id"),
				rs.getObject("lookbook_id", UUID.class), rs.getObject("garment_id", UUID.class),
				Mode.valueOf(rs.getString("mode")), Stage.valueOf(rs.getString("stage")), rs.getString("notes"),
				rs.getString("last_notice"), rs.getString("pending_question"), rs.getInt("analysis_retries"),
				rs.getString("failure"), rs.getTimestamp("created_at").toInstant(),
				rs.getTimestamp("updated_at").toInstant(), rs.getLong("version"), rs.getBoolean("final_approved"),
				java.util.Arrays.stream((String[]) rs.getArray("delivered_parts").getArray())
						.map(DeliveredPart::valueOf).collect(java.util.stream.Collectors.toSet()));
	}

	private String[] parts(BotSession session) {
		return session.deliveredParts().stream().map(Enum::name).toArray(String[]::new);
	}
}
