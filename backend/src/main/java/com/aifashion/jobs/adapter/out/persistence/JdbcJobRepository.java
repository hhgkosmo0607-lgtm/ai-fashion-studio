package com.aifashion.jobs.adapter.out.persistence;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.JobInput;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.application.port.JobRepository;
import com.aifashion.jobs.domain.GenerationJob;
import com.aifashion.jobs.domain.Spending;
import com.aifashion.platform.id.Ids;
import com.aifashion.platform.money.Money;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Plain SQL because the queue needs {@code FOR UPDATE SKIP LOCKED} and {@code ON CONFLICT}, which Spring Data JDBC
 * does not express.
 */
@Repository
class JdbcJobRepository implements JobRepository {

	private static final String COLUMNS = """
			id, job_type, idempotency_key, lookbook_id, target_type, target_id, input::text AS input, priority,
			max_attempts, is_billable, estimated_cost_usd, created_at, version, status, attempt_count, next_run_at,
			locked_by, locked_until, actual_cost_usd, last_error_code, last_error_message, started_at, finished_at, updated_at
			""";

	private final JdbcClient jdbc;
	private final JsonMapper json;

	JdbcJobRepository(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	public boolean insertIfAbsent(GenerationJob job) {
		var s = job.snapshot();
		int rows = jdbc.sql("""
				INSERT INTO generation_jobs (id, job_type, idempotency_key, lookbook_id, target_type, target_id, input,
				    priority, max_attempts, is_billable, estimated_cost_usd, created_at, version, status, attempt_count,
				    next_run_at, actual_cost_usd, updated_at)
				VALUES (:id, :type, :key, :lookbookId, :targetType, :targetId, :input::jsonb, :priority, :maxAttempts,
				    :billable, :estimated, :createdAt, 0, :status, :attempts, :nextRunAt, :actual, :updatedAt)
				ON CONFLICT DO NOTHING
				""")
			.param("id", s.id())
			.param("type", s.type().name())
			.param("key", s.idempotencyKey())
			.param("lookbookId", s.lookbookId())
			.param("targetType", s.targetType())
			.param("targetId", s.targetId())
			.param("input", json.writeValueAsString(s.input().values()))
			.param("priority", s.priority())
			.param("maxAttempts", s.maxAttempts())
			.param("billable", s.billable())
			.param("estimated", s.estimatedCost().amount())
			.param("createdAt", ts(s.createdAt()))
			.param("status", s.status().name())
			.param("attempts", s.attemptCount())
			.param("nextRunAt", ts(s.nextRunAt()))
			.param("actual", s.actualCost().amount())
			.param("updatedAt", ts(s.updatedAt()))
			.update();
		return rows == 1;
	}

	@Override
	public Optional<GenerationJob> findById(UUID id) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM generation_jobs WHERE id = :id").param("id", id).query(this::map).optional();
	}

	@Override
	public Optional<GenerationJob> findByIdempotencyKey(String key) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM generation_jobs WHERE idempotency_key = :key")
			.param("key", key)
			.query(this::map)
			.optional();
	}

	@Override
	public List<GenerationJob> findByLookbook(UUID lookbookId) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM generation_jobs WHERE lookbook_id = :id ORDER BY created_at")
			.param("id", lookbookId)
			.query(this::map)
			.list();
	}

	@Override
	public Optional<GenerationJob> findActive(JobType type, UUID targetId) {
		return jdbc.sql("SELECT " + COLUMNS + """
				 FROM generation_jobs WHERE job_type = :type AND target_id = :targetId AND status IN ('QUEUED', 'RUNNING')
				""").param("type", type.name()).param("targetId", targetId).query(this::map).optional();
	}

	@Override
	public void update(GenerationJob job) {
		var s = job.snapshot();
		int rows = jdbc.sql("""
				UPDATE generation_jobs SET status = :status, attempt_count = :attempts, max_attempts = :maxAttempts,
				    next_run_at = :nextRunAt,
				    locked_by = :lockedBy, locked_until = :lockedUntil, actual_cost_usd = :actual,
				    last_error_code = :errorCode, last_error_message = :errorMessage, started_at = :startedAt,
				    finished_at = :finishedAt, updated_at = :updatedAt, version = version + 1
				WHERE id = :id AND version = :version
				""")
			.param("status", s.status().name())
			.param("attempts", s.attemptCount())
			.param("maxAttempts", s.maxAttempts())
			.param("nextRunAt", ts(s.nextRunAt()))
			.param("lockedBy", s.lockedBy())
			.param("lockedUntil", ts(s.lockedUntil()))
			.param("actual", s.actualCost().amount())
			.param("errorCode", s.lastErrorCode())
			.param("errorMessage", s.lastErrorMessage())
			.param("startedAt", ts(s.startedAt()))
			.param("finishedAt", ts(s.finishedAt()))
			.param("updatedAt", ts(s.updatedAt()))
			.param("id", s.id())
			.param("version", s.version())
			.update();
		if (rows != 1) {
			throw new OptimisticLockingFailureException("job " + s.id() + " was changed concurrently");
		}
	}

	@Override
	public Optional<GenerationJob> lockNextRunnable(Instant now) {
		return jdbc.sql("SELECT " + COLUMNS + """
				 FROM generation_jobs
				WHERE status = 'QUEUED' AND next_run_at <= :now
				ORDER BY priority DESC, created_at
				LIMIT 1
				FOR UPDATE SKIP LOCKED
				""").param("now", ts(now)).query(this::map).optional();
	}

	@Override
	public boolean extendLease(UUID id, int attemptNo, String workerId, Instant until) {
		return jdbc.sql("""
				UPDATE generation_jobs SET locked_until = :until
				WHERE id = :id AND status = 'RUNNING' AND attempt_count = :attemptNo AND locked_by = :workerId
				""")
			.param("until", ts(until))
			.param("id", id)
			.param("attemptNo", attemptNo)
			.param("workerId", workerId)
			.update() == 1;
	}

	@Override
	public List<UUID> findExpiredLeases(Instant now) {
		return jdbc.sql("SELECT id FROM generation_jobs WHERE status = 'RUNNING' AND locked_until < :now")
			.param("now", ts(now))
			.query(UUID.class)
			.list();
	}

	@Override
	public List<UUID> findQuotaBlockedDue(Instant now) {
		return jdbc.sql("SELECT id FROM generation_jobs WHERE status = 'BLOCKED_QUOTA' AND next_run_at <= :now ORDER BY created_at")
			.param("now", ts(now))
			.query(UUID.class)
			.list();
	}

	@Override
	public List<UUID> findRunningNotHeldBy(String workerId) {
		return jdbc.sql("SELECT id FROM generation_jobs WHERE status = 'RUNNING' AND locked_by IS DISTINCT FROM :workerId")
			.param("workerId", workerId)
			.query(UUID.class)
			.list();
	}

	@Override
	public boolean anyQueuedOrRunning() {
		return jdbc.sql("SELECT EXISTS (SELECT 1 FROM generation_jobs WHERE status IN ('QUEUED', 'RUNNING'))")
			.query(Boolean.class)
			.single();
	}

	@Override
	public void postponeQuotaBlocked(Instant until) {
		jdbc.sql("UPDATE generation_jobs SET next_run_at = :until WHERE status = 'BLOCKED_QUOTA' AND next_run_at < :until")
			.param("until", ts(until))
			.update();
	}

	@Override
	public com.aifashion.jobs.api.QuotaWait quotaWait() {
		return jdbc.sql("SELECT count(*) AS n, min(next_run_at) AS next FROM generation_jobs WHERE status = 'BLOCKED_QUOTA'")
			.query((rs, row) -> {
				var next = rs.getTimestamp("next");
				return new com.aifashion.jobs.api.QuotaWait(rs.getInt("n"), next == null ? null : next.toInstant());
			})
			.single();
	}

	@Override
	public void insertAttempt(UUID jobId, int attemptNo, int callNo, UUID lookbookId, AttemptRecord a, String status,
			String errorCode, String errorDetail, Instant startedAt, Instant finishedAt) {
		jdbc.sql("""
				INSERT INTO generation_attempts (id, job_id, attempt_no, call_no, provider, model, operation, request_hash,
				    provider_request_id, status, input_tokens, output_tokens, image_count, cost_usd, cost_source,
				    latency_ms, error_code, error_detail, lookbook_id, started_at, finished_at)
				VALUES (:id, :jobId, :attemptNo, :callNo, :provider, :model, :operation, :requestHash, :providerRequestId, :status,
				    :inputTokens, :outputTokens, :imageCount, :cost, :costSource, :latencyMs, :errorCode, :errorDetail,
				    :lookbookId, :startedAt, :finishedAt)
				ON CONFLICT (job_id, attempt_no, call_no) DO NOTHING
				""")
			.param("id", Ids.newId())
			.param("jobId", jobId)
			.param("attemptNo", attemptNo)
			.param("callNo", callNo)
			.param("provider", a.provider())
			.param("model", a.model())
			.param("operation", a.operation().name().toLowerCase())
			.param("requestHash", a.requestHash())
			.param("providerRequestId", a.providerRequestId())
			.param("status", status)
			.param("inputTokens", a.inputTokens())
			.param("outputTokens", a.outputTokens())
			.param("imageCount", a.imageCount())
			.param("cost", a.cost().amount())
			.param("costSource", a.costSource().name())
			.param("latencyMs", (int) Math.min(a.latencyMs(), Integer.MAX_VALUE))
			.param("errorCode", errorCode)
			.param("errorDetail", errorDetail)
			.param("lookbookId", lookbookId)
			.param("startedAt", ts(startedAt))
			.param("finishedAt", ts(finishedAt))
			.update();
	}

	@Override
	public Spending spending(Instant dayStart, Instant monthStart, UUID lookbookId) {
		return jdbc.sql("""
				SELECT
				  (SELECT COALESCE(SUM(cost_usd), 0) FROM generation_attempts WHERE started_at >= :dayStart) AS today,
				  (SELECT COALESCE(SUM(cost_usd), 0) FROM generation_attempts WHERE started_at >= :monthStart) AS month,
				  (SELECT COALESCE(SUM(cost_usd), 0) FROM generation_attempts WHERE lookbook_id = :lookbookId) AS lookbook,
				  (SELECT COALESCE(SUM(estimated_cost_usd), 0) FROM generation_jobs
				     WHERE status = 'RUNNING' AND is_billable) AS reserved,
				  (SELECT COALESCE(SUM(estimated_cost_usd), 0) FROM generation_jobs
				     WHERE status = 'RUNNING' AND is_billable AND lookbook_id = :lookbookId) AS lookbook_reserved
				""")
			.param("dayStart", ts(dayStart))
			.param("monthStart", ts(monthStart))
			.param("lookbookId", lookbookId)
			.query((rs, n) -> new Spending(money(rs, "today"), money(rs, "month"), money(rs, "lookbook"),
					money(rs, "reserved"), money(rs, "lookbook_reserved")))
			.single();
	}

	private GenerationJob map(ResultSet rs, int row) throws SQLException {
		return GenerationJob.restore(new GenerationJob.Snapshot(rs.getObject("id", UUID.class),
				JobType.valueOf(rs.getString("job_type")), rs.getString("idempotency_key"),
				rs.getObject("lookbook_id", UUID.class), rs.getString("target_type"), rs.getObject("target_id", UUID.class),
				input(rs.getString("input")), rs.getInt("priority"), rs.getInt("max_attempts"), rs.getBoolean("is_billable"),
				money(rs, "estimated_cost_usd"), instant(rs, "created_at"), rs.getInt("version"),
				JobStatus.valueOf(rs.getString("status")), rs.getInt("attempt_count"), instant(rs, "next_run_at"),
				rs.getString("locked_by"), instant(rs, "locked_until"), money(rs, "actual_cost_usd"),
				rs.getString("last_error_code"), rs.getString("last_error_message"), instant(rs, "started_at"),
				instant(rs, "finished_at"), instant(rs, "updated_at")));
	}

	private JobInput input(String text) {
		return new JobInput(json.readValue(text, new TypeReference<Map<String, Object>>() {
		}));
	}

	private static Money money(ResultSet rs, String column) throws SQLException {
		BigDecimal value = rs.getBigDecimal(column);
		return value == null ? Money.ZERO : Money.usd(value);
	}

	private static Instant instant(ResultSet rs, String column) throws SQLException {
		Timestamp value = rs.getTimestamp(column);
		return value == null ? null : value.toInstant();
	}

	private static Timestamp ts(Instant instant) {
		return instant == null ? null : Timestamp.from(instant);
	}

}
