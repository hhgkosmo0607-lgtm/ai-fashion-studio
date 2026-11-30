package com.aifashion.publishing.adapter.out.r2;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;

import com.aifashion.publishing.application.port.PublicStore;
import com.aifashion.publishing.application.port.PublishException;

/**
 * Cloudflare R2 through its S3 API (developers.cloudflare.com/r2/api/s3, checked 2026-11-20). The bucket stays
 * private: readers get a presigned address that works for an hour. If {@code publicBaseUrl} is set (a bucket with
 * public access turned on) that plain address is handed out instead, for the case Instagram refuses signed ones.
 */
public class R2Store implements PublicStore {

	private static final long READABLE_SECONDS = 3600;

	private final String host;
	private final String bucket;
	private final String publicBaseUrl;
	private final SigV4 signer;
	private final HttpClient http;
	private final Clock clock;

	/** @param endpoint e.g. https://ACCOUNT_ID.r2.cloudflarestorage.com */
	public R2Store(String endpoint, String bucket, String accessKeyId, String secretAccessKey, String publicBaseUrl,
			HttpClient http, Clock clock) {
		this.host = URI.create(endpoint).getAuthority();
		this.bucket = bucket;
		this.publicBaseUrl = publicBaseUrl == null || publicBaseUrl.isBlank() ? null : publicBaseUrl.replaceAll("/+$", "");
		this.signer = new SigV4(accessKeyId, secretAccessKey, "auto");
		this.http = http;
		this.clock = clock;
	}

	@Override
	public URI put(String key, byte[] bytes, String contentType) {
		String path = "/" + bucket + "/" + key;
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("https://" + host + SigV4.encodePath(path)))
			.timeout(Duration.ofMinutes(2)).header("Content-Type", contentType)
			.PUT(HttpRequest.BodyPublishers.ofByteArray(bytes));
		signer.headers("PUT", host, path, SigV4.sha256(bytes), clock.instant()).forEach(request::header);
		send("put", request.build());
		return publicBaseUrl != null ? URI.create(publicBaseUrl + SigV4.encodePath("/" + key))
				: signer.presignGet(host, path, clock.instant(), READABLE_SECONDS);
	}

	@Override
	public void delete(String key) {
		String path = "/" + bucket + "/" + key;
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("https://" + host + SigV4.encodePath(path)))
			.timeout(Duration.ofSeconds(30)).DELETE();
		signer.headers("DELETE", host, path, SigV4.sha256(new byte[0]), clock.instant()).forEach(request::header);
		send("delete", request.build());
	}

	private void send(String what, HttpRequest request) {
		try {
			HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
			int status = response.statusCode();
			if (status < 200 || status >= 300) {
				// the body may echo the request; the status is enough to act on
				throw new PublishException("STORE_" + status, "public store " + what + " failed with HTTP " + status,
						status == 429 || status >= 500);
			}
		}
		catch (IOException e) {
			throw new PublishException("STORE_NETWORK", "public store " + what + ": network error", true);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new PublishException("STORE_INTERRUPTED", "public store " + what + ": interrupted", true);
		}
	}

}
