package com.aifashion.explainer.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.application.port.ExplainerImageRepository;
import com.aifashion.explainer.domain.ExplainerImage;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcExplainerImageRepository implements ExplainerImageRepository {
	private final JdbcClient jdbc;
	private final Clock clock;

	JdbcExplainerImageRepository(JdbcClient jdbc, Clock clock) { this.jdbc = jdbc; this.clock = clock; }

	@Override
	public void insert(ExplainerImage image, UUID jobId) {
		var s = image.snapshot();
		jdbc.sql("""
				INSERT INTO explainer_images (id, explainer_id, slide_id, attempt, status, job_id, created_at, updated_at)
				VALUES (:id, :explainerId, :slideId, :attempt, :status, :jobId, :createdAt, :updatedAt)
				""").param("id", s.id()).param("explainerId", s.explainerId()).param("slideId", s.slideId())
				.param("attempt", s.attempt()).param("status", s.status().name()).param("jobId", jobId)
				.param("createdAt", Timestamp.from(s.createdAt())).param("updatedAt", Timestamp.from(s.updatedAt())).update();
	}

	@Override
	public void update(ExplainerImage image) {
		var s = image.snapshot();
		int rows = jdbc.sql("""
				UPDATE explainer_images SET status = :status, storage_key = :storageKey, sha256 = :sha256,
				width = :width, height = :height, failure = :failure, quality = :quality, quality_note = :qualityNote, updated_at = :updatedAt, version = version + 1
				WHERE id = :id AND version = :version
				""").param("id", s.id()).param("status", s.status().name()).param("storageKey", s.storageKey())
				.param("sha256", s.sha256()).param("width", s.width()).param("height", s.height())
				.param("failure", s.failure()).param("quality", s.quality() == null ? null : s.quality().name())
				.param("qualityNote", s.qualityNote()).param("updatedAt", Timestamp.from(s.updatedAt()))
				.param("version", s.version()).update();
		if (rows != 1) {
			throw new OptimisticLockingFailureException("explainer image " + s.id() + " was changed concurrently");
		}
	}

	@Override
	public Optional<ExplainerImage> findById(UUID id) {
		return jdbc.sql("SELECT * FROM explainer_images WHERE id = :id").param("id", id).query(this::map).optional();
	}

	@Override
	public List<ExplainerImage> forExplainer(UUID explainerId) {
		return jdbc.sql("SELECT * FROM explainer_images WHERE explainer_id = :id ORDER BY slide_id, attempt DESC")
				.param("id", explainerId).query(this::map).list();
	}

	@Override
	public Optional<ExplainerImage> latestForSlide(UUID explainerId, String slideId) {
		return jdbc.sql("SELECT * FROM explainer_images WHERE explainer_id = :id AND slide_id = :slideId ORDER BY attempt DESC LIMIT 1")
				.param("id", explainerId).param("slideId", slideId).query(this::map).optional();
	}

	private ExplainerImage map(ResultSet rs, int n) throws SQLException {
		return ExplainerImage.restore(new ExplainerImage.Snapshot(rs.getObject("id", UUID.class),
				rs.getObject("explainer_id", UUID.class), rs.getString("slide_id"), rs.getInt("attempt"),
				ExplainerImage.Status.valueOf(rs.getString("status")), rs.getString("storage_key"), rs.getString("sha256"),
				rs.getInt("width"), rs.getInt("height"), rs.getString("failure"),
				rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant(), rs.getInt("version"),
				rs.getString("quality") == null ? null : ExplainerImage.Quality.valueOf(rs.getString("quality")),
				rs.getString("quality_note")), clock);
	}
}
