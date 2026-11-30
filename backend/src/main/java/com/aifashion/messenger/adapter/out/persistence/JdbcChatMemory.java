package com.aifashion.messenger.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.messenger.application.port.ChatMemory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** bot_chat_garments and bot_size_requests (V10). */
@Repository
class JdbcChatMemory implements ChatMemory {

	private final JdbcClient jdbc;
	private final Clock clock;

	JdbcChatMemory(JdbcClient jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	@Override
	public Optional<UUID> lastGarment(long chatId) {
		return jdbc.sql("SELECT garment_id FROM bot_chat_garments WHERE chat_id = :id").param("id", chatId)
			.query(UUID.class)
			.optional();
	}

	@Override
	public void rememberGarment(long chatId, UUID garmentId) {
		jdbc.sql("""
				INSERT INTO bot_chat_garments (chat_id, garment_id, updated_at) VALUES (:id, :garment, :now)
				ON CONFLICT (chat_id) DO UPDATE SET garment_id = :garment, updated_at = :now
				""").param("id", chatId).param("garment", garmentId).param("now", Timestamp.from(clock.instant())).update();
	}

	@Override
	public void rememberSizeChart(UUID sizeChartId, long chatId) {
		jdbc.sql("""
				INSERT INTO bot_size_requests (size_chart_id, chat_id, created_at) VALUES (:chart, :id, :now)
				ON CONFLICT (size_chart_id) DO NOTHING
				""").param("chart", sizeChartId).param("id", chatId).param("now", Timestamp.from(clock.instant())).update();
	}

	@Override
	public void rememberExplainer(UUID explainerId, long chatId) {
		jdbc.sql("""
				INSERT INTO bot_explainer_requests (explainer_id, chat_id, last_status, updated_at) VALUES (:id, :chat, NULL, :now)
				ON CONFLICT (explainer_id) DO NOTHING
				""").param("id", explainerId).param("chat", chatId).param("now", Timestamp.from(clock.instant())).update();
	}

	@Override
	public Optional<Long> chatOfExplainer(UUID explainerId) {
		return jdbc.sql("SELECT chat_id FROM bot_explainer_requests WHERE explainer_id = :id").param("id", explainerId)
			.query(Long.class)
			.optional();
	}

	@Override
	public List<ExplainerRequest> openExplainers() {
		return jdbc.sql("""
				SELECT explainer_id, chat_id, last_status FROM bot_explainer_requests
				WHERE last_status IS NULL OR last_status NOT IN ('DELIVERED', 'FAILED')
				""").query((rs, n) -> new ExplainerRequest(rs.getObject("explainer_id", UUID.class), rs.getLong("chat_id"),
						rs.getString("last_status"))).list();
	}

	@Override
	public void explainerTold(UUID explainerId, String status) {
		jdbc.sql("UPDATE bot_explainer_requests SET last_status = :status, updated_at = :now WHERE explainer_id = :id")
			.param("status", status).param("now", Timestamp.from(clock.instant())).param("id", explainerId).update();
	}

	@Override
	public Optional<Long> chatOfSizeChart(UUID sizeChartId) {
		return jdbc.sql("SELECT chat_id FROM bot_size_requests WHERE size_chart_id = :chart").param("chart", sizeChartId)
			.query(Long.class)
			.optional();
	}

}
