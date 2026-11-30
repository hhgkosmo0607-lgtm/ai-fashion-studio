package com.aifashion.explainer.adapter.out.persistence;

import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.application.port.TranslationRepository;
import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.explainer.domain.Translation;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** explainer_translations (V21): one row per piece. */
@Repository
class JdbcTranslationRepository implements TranslationRepository {

	private final JdbcClient jdbc;
	private final JsonMapper json;

	JdbcTranslationRepository(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	public void save(Translation t) {
		jdbc.sql("""
				INSERT INTO explainer_translations (explainer_id, lang, source_hash, status, manuscript, failure, updated_at)
				VALUES (:id, 'zh-CN', :hash, :status, CAST(:manuscript AS jsonb), :failure, :updatedAt)
				ON CONFLICT (explainer_id) DO UPDATE SET source_hash = EXCLUDED.source_hash, status = EXCLUDED.status,
				    manuscript = EXCLUDED.manuscript, failure = EXCLUDED.failure, updated_at = EXCLUDED.updated_at
				""")
			.param("id", t.explainerId())
			.param("hash", t.sourceHash())
			.param("status", t.status().name())
			.param("manuscript", t.manuscript() == null ? null : json.writeValueAsString(t.manuscript()))
			.param("failure", t.failure())
			.param("updatedAt", Timestamp.from(t.updatedAt()))
			.update();
	}

	@Override
	public Optional<Translation> find(UUID explainerId) {
		return jdbc.sql("""
				SELECT explainer_id, source_hash, status, manuscript::text AS manuscript, failure, updated_at
				FROM explainer_translations WHERE explainer_id = :id
				""")
			.param("id", explainerId)
			.query((rs, n) -> {
				String manuscript = rs.getString("manuscript");
				return new Translation(rs.getObject("explainer_id", UUID.class), rs.getString("source_hash"),
						Translation.Status.valueOf(rs.getString("status")),
						manuscript == null ? null : json.readValue(manuscript, Manuscript.class), rs.getString("failure"),
						rs.getTimestamp("updated_at").toInstant());
			})
			.optional();
	}
}
