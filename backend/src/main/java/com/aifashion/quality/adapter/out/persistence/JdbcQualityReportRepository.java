package com.aifashion.quality.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.aifashion.platform.id.Ids;
import com.aifashion.quality.api.EvaluationResult;
import com.aifashion.quality.api.ReportView;
import com.aifashion.quality.api.Verdict;
import com.aifashion.quality.application.port.QualityReportRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcQualityReportRepository implements QualityReportRepository {

	private final JdbcClient jdbc;
	private final JsonMapper json;
	private final Clock clock;

	JdbcQualityReportRepository(JdbcClient jdbc, JsonMapper json, Clock clock) {
		this.jdbc = jdbc;
		this.json = json;
		this.clock = clock;
	}

	@Override
	public void save(UUID subjectId, String evaluator, String criteriaVersion, Map<String, EvaluationResult.Score> scores,
			Verdict verdict, String summary, List<String> fixHints) {
		jdbc.sql("""
				INSERT INTO quality_reports (id, subject_type, subject_id, evaluator, criteria_version, scores, verdict,
				    summary, fix_hints, created_at)
				VALUES (:id, 'ASSET', :subject, :evaluator, :version, CAST(:scores AS jsonb), :verdict, :summary,
				    CAST(:hints AS jsonb), :createdAt)
				""")
			.param("id", Ids.newId(clock))
			.param("subject", subjectId)
			.param("evaluator", evaluator)
			.param("version", criteriaVersion)
			.param("scores", json.writeValueAsString(scores))
			.param("verdict", verdict.name())
			.param("summary", summary)
			.param("hints", json.writeValueAsString(fixHints))
			.param("createdAt", Timestamp.from(clock.instant()))
			.update();
	}

	@Override
	public java.util.Optional<ReportView> latest(UUID subjectId) {
		return jdbc.sql("""
				SELECT verdict, scores::text AS scores, summary, fix_hints::text AS hints, created_at FROM quality_reports
				WHERE subject_id = :id ORDER BY created_at DESC LIMIT 1
				""").param("id", subjectId).query((rs, n) -> new ReportView(Verdict.valueOf(rs.getString("verdict")),
				json.readValue(rs.getString("scores"), new TypeReference<Map<String, EvaluationResult.Score>>() {
				}), rs.getString("summary"), json.readValue(rs.getString("hints"), new TypeReference<List<String>>() {
				}), rs.getTimestamp("created_at").toInstant())).optional();
	}

}
