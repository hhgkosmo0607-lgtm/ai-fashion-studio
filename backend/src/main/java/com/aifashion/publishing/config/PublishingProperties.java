package com.aifashion.publishing.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Publishing is off until every value of both parts is set (.env; see docs/TRACKS.md §8). */
@ConfigurationProperties("app.publishing")
public record PublishingProperties(R2 r2, Instagram instagram) {

	/** @param publicBaseUrl optional: hand out this plain address instead of presigned ones */
	public record R2(String accountId, String bucket, String accessKeyId, String secretAccessKey, String publicBaseUrl) {
	}

	/**
	 * @param pollInterval the documentation suggests asking for a container's status about once a minute, for at most
	 * five minutes
	 */
	public record Instagram(String baseUrl, String userId, String accessToken, Duration pollInterval, Duration pollLimit) {
	}

}
