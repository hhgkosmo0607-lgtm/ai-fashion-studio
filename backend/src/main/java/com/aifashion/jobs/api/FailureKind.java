package com.aifashion.jobs.api;

/**
 * How a handler failed. Every ImageGenerator (and other paid adapter) must map its errors onto these,
 * which is what lets the worker treat providers interchangeably.
 */
public enum FailureKind {

	/** network, 5xx, 429: retry with backoff while attempts remain */
	TRANSIENT,
	/** took too long: retry while attempts remain (the call may still have been billed) */
	TIMEOUT,
	/** the provider refused the content: retrying the same request will not help */
	POLICY_REJECTED,
	/** subscription usage limit: stop and wait, never fall through to paid credits */
	QUOTA_EXHAUSTED,
	/** bad input or a bug: no retry */
	PERMANENT

}
