package com.aifashion.jobs.api;

import java.util.UUID;

public record JobContext(UUID jobId, JobType type, int attemptNo, UUID lookbookId, String targetType, UUID targetId,
		JobInput input) {
}
