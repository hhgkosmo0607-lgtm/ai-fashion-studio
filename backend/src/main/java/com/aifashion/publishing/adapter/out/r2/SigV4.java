package com.aifashion.publishing.adapter.out.r2;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * AWS Signature Version 4 for an S3-compatible store, only as much as putting, deleting and presigning one object
 * needs. Checked against the presigned-URL example in the S3 documentation (SigV4Test).
 */
final class SigV4 {

	static final String UNSIGNED = "UNSIGNED-PAYLOAD";
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

	private final String accessKeyId;
	private final String secretAccessKey;
	private final String region;

	SigV4(String accessKeyId, String secretAccessKey, String region) {
		this.accessKeyId = accessKeyId;
		this.secretAccessKey = secretAccessKey;
		this.region = region;
	}

	/** An address that lets anyone GET the object until it expires. */
	URI presignGet(String host, String path, Instant now, long expiresSeconds) {
		String scope = DAY.format(now) + "/" + region + "/s3/aws4_request";
		Map<String, String> query = new TreeMap<>();
		query.put("X-Amz-Algorithm", "AWS4-HMAC-SHA256");
		query.put("X-Amz-Credential", accessKeyId + "/" + scope);
		query.put("X-Amz-Date", STAMP.format(now));
		query.put("X-Amz-Expires", String.valueOf(expiresSeconds));
		query.put("X-Amz-SignedHeaders", "host");
		String canonicalQuery = canonicalQuery(query);
		String canonical = "GET\n" + encodePath(path) + "\n" + canonicalQuery + "\nhost:" + host + "\n\nhost\n" + UNSIGNED;
		String signature = sign(canonical, now, scope);
		return URI.create("https://" + host + encodePath(path) + "?" + canonicalQuery + "&X-Amz-Signature=" + signature);
	}

	/**
	 * Headers to send with a request for one object. The Host header is the one the HTTP client sends by itself.
	 *
	 * @param payloadHash hex SHA-256 of the body
	 */
	Map<String, String> headers(String method, String host, String path, String payloadHash, Instant now) {
		String scope = DAY.format(now) + "/" + region + "/s3/aws4_request";
		String stamp = STAMP.format(now);
		String canonical = method + "\n" + encodePath(path) + "\n\nhost:" + host + "\nx-amz-content-sha256:" + payloadHash
				+ "\nx-amz-date:" + stamp + "\n\nhost;x-amz-content-sha256;x-amz-date\n" + payloadHash;
		Map<String, String> headers = new TreeMap<>();
		headers.put("x-amz-content-sha256", payloadHash);
		headers.put("x-amz-date", stamp);
		headers.put("Authorization", "AWS4-HMAC-SHA256 Credential=" + accessKeyId + "/" + scope
				+ ", SignedHeaders=host;x-amz-content-sha256;x-amz-date, Signature=" + sign(canonical, now, scope));
		return headers;
	}

	static String sha256(byte[] bytes) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	private String sign(String canonicalRequest, Instant now, String scope) {
		String toSign = "AWS4-HMAC-SHA256\n" + STAMP.format(now) + "\n" + scope + "\n"
				+ sha256(canonicalRequest.getBytes(StandardCharsets.UTF_8));
		byte[] key = hmac(("AWS4" + secretAccessKey).getBytes(StandardCharsets.UTF_8), DAY.format(now));
		key = hmac(hmac(hmac(key, region), "s3"), "aws4_request");
		return HexFormat.of().formatHex(hmac(key, toSign));
	}

	private static byte[] hmac(byte[] key, String data) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(key, "HmacSHA256"));
			return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String canonicalQuery(Map<String, String> sorted) {
		StringBuilder out = new StringBuilder();
		sorted.forEach((k, v) -> out.append(out.isEmpty() ? "" : "&").append(encode(k)).append('=').append(encode(v)));
		return out.toString();
	}

	/** Each segment is percent-encoded; the slashes between them stay. */
	static String encodePath(String path) {
		StringBuilder out = new StringBuilder();
		for (String segment : path.split("/", -1)) {
			out.append(out.isEmpty() && segment.isEmpty() ? "" : "/").append(encode(segment));
		}
		return out.toString().startsWith("/") ? out.toString() : "/" + out;
	}

	private static String encode(String value) {
		StringBuilder out = new StringBuilder();
		for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
			char c = (char) (b & 0xff);
			if (c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '-' || c == '_' || c == '.' || c == '~') {
				out.append(c);
			}
			else {
				out.append('%').append(HexFormat.of().withUpperCase().toHexDigits(b));
			}
		}
		return out.toString();
	}

}
