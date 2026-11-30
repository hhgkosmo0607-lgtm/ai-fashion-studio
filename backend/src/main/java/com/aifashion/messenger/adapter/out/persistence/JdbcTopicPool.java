package com.aifashion.messenger.adapter.out.persistence;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.messenger.application.port.TopicPool;
import com.aifashion.platform.id.Ids;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** daily_topics (V22, the pool) and auto_pieces (V23). */
@Repository
class JdbcTopicPool implements TopicPool {

	private final JdbcClient jdbc;
	private final Clock clock;

	JdbcTopicPool(JdbcClient jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	@Override
	public List<Topic> topics() {
		return jdbc.sql("SELECT id, lane, topic, used_on, explainer_id FROM daily_topics ORDER BY used_on NULLS FIRST, created_at")
			.query(JdbcTopicPool::topic).list();
	}

	@Override
	public Topic add(Lane lane, String topic) {
		UUID id = Ids.newId(clock);
		jdbc.sql("INSERT INTO daily_topics (id, lane, topic, created_at) VALUES (:id, :lane, :topic, :now)")
			.param("id", id).param("lane", lane.name()).param("topic", topic).param("now", Timestamp.from(clock.instant())).update();
		return new Topic(id, lane, topic, null, null);
	}

	@Override
	public void remove(UUID topicId) {
		jdbc.sql("DELETE FROM daily_topics WHERE id = :id AND used_on IS NULL").param("id", topicId).update();
	}

	@Override
	public Optional<Topic> next(Lane lane) {
		return jdbc.sql("""
				SELECT id, lane, topic, used_on, explainer_id FROM daily_topics
				WHERE lane = :lane AND used_on IS NULL ORDER BY created_at LIMIT 1
				""").param("lane", lane.name()).query(JdbcTopicPool::topic).optional();
	}

	@Override
	public void markUsed(UUID topicId, LocalDate date, UUID explainerId) {
		jdbc.sql("UPDATE daily_topics SET used_on = :date, explainer_id = :explainer WHERE id = :id")
			.param("date", Date.valueOf(date)).param("explainer", explainerId).param("id", topicId).update();
	}

	@Override
	public void remember(UUID explainerId, Lane lane) {
		jdbc.sql("INSERT INTO auto_pieces (explainer_id, lane, created_at) VALUES (:id, :lane, :now) ON CONFLICT DO NOTHING")
			.param("id", explainerId).param("lane", lane == null ? null : lane.name()).param("now", Timestamp.from(clock.instant()))
			.update();
	}

	@Override
	public List<Piece> recent(int limit) {
		return jdbc.sql("SELECT explainer_id, lane, created_at FROM auto_pieces ORDER BY created_at DESC LIMIT :limit")
			.param("limit", limit).query((rs, n) -> {
				String lane = rs.getString("lane");
				return new Piece(rs.getObject("explainer_id", UUID.class), lane == null ? null : Lane.valueOf(lane),
						rs.getTimestamp("created_at").toInstant());
			}).list();
	}

	@Override
	public boolean automatic(UUID explainerId) {
		return jdbc.sql("SELECT count(*) FROM auto_pieces WHERE explainer_id = :id").param("id", explainerId)
			.query(Integer.class).single() > 0;
	}

	private static Topic topic(ResultSet rs, int n) throws SQLException {
		Date used = rs.getDate("used_on");
		return new Topic(rs.getObject("id", UUID.class), Lane.valueOf(rs.getString("lane")), rs.getString("topic"),
				used == null ? null : used.toLocalDate(), rs.getObject("explainer_id", UUID.class));
	}
}
