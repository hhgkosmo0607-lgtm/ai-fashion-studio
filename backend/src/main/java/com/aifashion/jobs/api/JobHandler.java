package com.aifashion.jobs.api;

/**
 * SPI implemented by feature modules (e.g. generation registers GENERATE_OUTFIT_IMAGE). The jobs module
 * never imports feature modules; it only finds handlers by type.
 *
 * <p>Handlers run outside any database transaction and may take minutes. They should not throw;
 * an unexpected exception is treated as a {@link FailureKind#TRANSIENT} failure.
 */
public interface JobHandler {

	JobType type();

	JobOutcome handle(JobContext context);

	/**
	 * The job ended without a result and will not run again by itself: its tries are used up, its worker died on the
	 * last one, or it was cancelled. The handler moves whatever it was working on out of its "in progress" state
	 * (failed, or usable without the result), so nothing waits for a job that is gone. Called in its own transaction
	 * after the job's end is saved; it may be called for a target that was already settled and must then do nothing.
	 *
	 * @param code the last error code, or CANCELLED
	 */
	default void abandoned(JobContext context, String code) {
	}

}
