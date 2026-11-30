package com.aifashion.publishing.adapter.out.r2;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SigV4Test {

	/** The presigned-URL example of the Amazon S3 API reference ("Authenticating Requests: Using Query Parameters"). */
	@Test
	void presignMatchesTheDocumentedExample() {
		SigV4 signer = new SigV4("AKIAIOSFODNN7EXAMPLE", "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY", "us-east-1");
		String url = signer.presignGet("examplebucket.s3.amazonaws.com", "/test.txt", Instant.parse("2013-05-24T00:00:00Z"), 86400)
			.toString();
		assertThat(url).startsWith("https://examplebucket.s3.amazonaws.com/test.txt?X-Amz-Algorithm=AWS4-HMAC-SHA256"
				+ "&X-Amz-Credential=AKIAIOSFODNN7EXAMPLE%2F20130524%2Fus-east-1%2Fs3%2Faws4_request"
				+ "&X-Amz-Date=20130524T000000Z&X-Amz-Expires=86400&X-Amz-SignedHeaders=host");
		assertThat(url).endsWith("&X-Amz-Signature=aeeed9bbccd4d02ee5c0109b86d86835f995330da4c265957d157751f604d404");
	}

	@Test
	void requestHeadersSignHostDateAndBody() {
		SigV4 signer = new SigV4("KEY", "SECRET", "auto");
		var headers = signer.headers("PUT", "acc.r2.cloudflarestorage.com", "/bucket/ig/a/01.jpg", SigV4.sha256(new byte[] { 1 }),
				Instant.parse("2026-11-20T00:00:00Z"));
		assertThat(headers.get("x-amz-date")).isEqualTo("20261120T000000Z");
		assertThat(headers.get("Authorization")).startsWith("AWS4-HMAC-SHA256 Credential=KEY/20261120/auto/s3/aws4_request, "
				+ "SignedHeaders=host;x-amz-content-sha256;x-amz-date, Signature=").doesNotContain("SECRET");
	}

	@Test
	void pathSegmentsAreEncodedButSlashesStay() {
		assertThat(SigV4.encodePath("/bucket/a b/01.jpg")).isEqualTo("/bucket/a%20b/01.jpg");
	}

}
