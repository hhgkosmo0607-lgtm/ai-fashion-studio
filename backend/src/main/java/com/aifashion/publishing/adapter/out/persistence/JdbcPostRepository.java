package com.aifashion.publishing.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.publishing.application.port.PostRepository;
import com.aifashion.publishing.domain.Post;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** instagram_posts (V24). */
@Repository
class JdbcPostRepository implements PostRepository {

	private static final String COLUMNS = "id, explainer_id, kind, status, export_id, container_id, media_id, permalink, failure, created_at, updated_at";

	private final JdbcClient jdbc;
	private final Clock clock;

	JdbcPostRepository(JdbcClient jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	@Override
	public void insert(Post p, UUID jobId) {
		jdbc.sql("""
				INSERT INTO instagram_posts (id, explainer_id, kind, status, export_id, job_id, created_at, updated_at)
				VALUES (:id, :explainer, :kind, :status, :export, :job, :created, :updated)""")
			.param("id", p.id()).param("explainer", p.explainerId()).param("kind", p.kind().name())
			.param("status", p.status().name()).param("export", p.exportId()).param("job", jobId)
			.param("created", Timestamp.from(p.createdAt())).param("updated", Timestamp.from(p.updatedAt())).update();
	}

	@Override
	public void save(Post p) {
		jdbc.sql("""
				UPDATE instagram_posts SET status = :status, container_id = :container, media_id = :media,
				       permalink = :permalink, failure = :failure, updated_at = :updated WHERE id = :id""")
			.param("id", p.id()).param("status", p.status().name()).param("container", p.containerId())
			.param("media", p.mediaId()).param("permalink", p.permalink()).param("failure", p.failure())
			.param("updated", Timestamp.from(p.updatedAt())).update();
	}

	@Override
	public void job(UUID postId, UUID jobId) {
		jdbc.sql("UPDATE instagram_posts SET job_id = :job WHERE id = :id").param("id", postId).param("job", jobId).update();
	}

	@Override
	public Optional<Post> find(UUID id) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM instagram_posts WHERE id = :id").param("id", id)
			.query(JdbcPostRepository::post).optional();
	}

	@Override
	public Optional<UUID> jobOf(UUID postId) {
		return jdbc.sql("SELECT job_id FROM instagram_posts WHERE id = :id AND job_id IS NOT NULL").param("id", postId)
			.query(UUID.class).optional();
	}

	@Override
	public List<Post> ofExplainer(UUID explainerId) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM instagram_posts WHERE explainer_id = :id ORDER BY created_at DESC")
			.param("id", explainerId).query(JdbcPostRepository::post).list();
	}

	@Override
	public List<Post> unannounced() {
		return jdbc.sql("SELECT " + COLUMNS + " FROM instagram_posts WHERE announced_at IS NULL AND status <> 'PENDING' ORDER BY updated_at")
			.query(JdbcPostRepository::post).list();
	}

	@Override
	public void announced(UUID postId) {
		jdbc.sql("UPDATE instagram_posts SET announced_at = :now WHERE id = :id").param("id", postId)
			.param("now", Timestamp.from(clock.instant())).update();
	}

	private static Post post(ResultSet rs, int row) throws SQLException {
		return new Post(rs.getObject("id", UUID.class), rs.getObject("explainer_id", UUID.class),
				Post.Kind.valueOf(rs.getString("kind")), Post.Status.valueOf(rs.getString("status")),
				rs.getObject("export_id", UUID.class), rs.getString("container_id"), rs.getString("media_id"),
				rs.getString("permalink"), rs.getString("failure"), rs.getTimestamp("created_at").toInstant(),
				rs.getTimestamp("updated_at").toInstant());
	}

}
