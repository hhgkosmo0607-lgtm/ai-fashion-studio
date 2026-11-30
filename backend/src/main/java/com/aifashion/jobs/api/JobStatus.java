package com.aifashion.jobs.api;

public enum JobStatus {

	QUEUED, RUNNING, SUCCEEDED, FAILED, CANCELLED,
	/** would exceed a USD limit; waits for the user to raise the limit or resume */
	BLOCKED_BUDGET,
	/** the subscription said "usage limit"; waits until the quota resets */
	BLOCKED_QUOTA;

	public boolean isActive() {
		return this == QUEUED || this == RUNNING;
	}

}
