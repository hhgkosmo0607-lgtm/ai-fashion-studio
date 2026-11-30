package com.aifashion.jobs.api;

import java.time.Instant;

/**
 * Jobs stopped by the ChatGPT plan's limit, for a notice in the web app.
 *
 * @param jobs how many jobs wait for the limit to reset
 * @param nextCheckAt when the next of them is tried again, or null when none waits
 */
public record QuotaWait(int jobs, Instant nextCheckAt) {
}
