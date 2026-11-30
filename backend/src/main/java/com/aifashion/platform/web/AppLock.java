package com.aifashion.platform.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * One shared password for a one-person app (ARCHITECTURE §5). Session tokens are signed, not stored: {expiry}.{nonce}.{hmac}
 * with a key derived from the password and a random secret file, so a restart keeps everyone logged in for the 30 days,
 * and changing APP_PASSWORD (or deleting the file) logs everyone out. Logout clears the cookie and blocks the token until the next restart. Five wrong passwords in a
 * row pause every login for five minutes.
 */
public class AppLock {

	static final String COOKIE = "afs_session";
	static final Duration SESSION_TTL = Duration.ofDays(30);

	/** Wrong passwords in a row before logins pause; guessing is then limited to about 1,400 tries a day. */
	static final int MAX_WRONG = 5;
	static final Duration PAUSE = Duration.ofMinutes(5);

	private int wrong;
	private Instant throttledUntil;
	private final byte[] passwordHash;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();
	private final Set<String> loggedOut = ConcurrentHashMap.newKeySet();
	private final byte[] signingKey;

	/**
	 * @param secret random bytes kept on this Mac only ({@link #loadSecret}). The signing key used to be the password's
	 *        SHA-256 alone, so one cookie was enough to try passwords offline at full speed and the limit on wrong
	 *        passwords meant nothing (review of 2026-11-27). Mixed with this secret, a cookie tells nothing about the
	 *        password to anyone who does not also have the file
	 */
	public AppLock(String password, byte[] secret, Clock clock) {
		this.passwordHash = password == null || password.isBlank() ? null : sha(password);
		this.signingKey = passwordHash == null ? null : hmac(secret, "afs-session-key:" + password);
		this.clock = clock;
	}

	/** The secret file, made with 32 random bytes on first use and readable by this user only. */
	public static byte[] loadSecret(java.nio.file.Path file) {
		try {
			if (java.nio.file.Files.exists(file)) {
				byte[] secret = java.nio.file.Files.readAllBytes(file);
				if (secret.length >= 32) {
					return secret;
				}
			}
			byte[] secret = new byte[32];
			new SecureRandom().nextBytes(secret);
			java.nio.file.Files.createDirectories(file.toAbsolutePath().getParent());
			java.nio.file.Files.write(file, secret);
			try {
				java.nio.file.Files.setPosixFilePermissions(file, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
			}
			catch (UnsupportedOperationException e) {
				// not a POSIX file system; the data folder's own permissions apply
			}
			return secret;
		}
		catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException("cannot read or create the session secret " + file, e);
		}
	}

	private static byte[] hmac(byte[] key, String text) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(key, "HmacSHA256"));
			return mac.doFinal(text.getBytes(StandardCharsets.UTF_8));
		}
		catch (java.security.GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	public boolean enabled() {
		return passwordHash != null;
	}

	/** When logins are refused again after too many wrong passwords, or null. */
	public synchronized Instant throttledUntil() {
		return throttledUntil != null && throttledUntil.isAfter(clock.instant()) ? throttledUntil : null;
	}

	/** @return a new session token, or null when the password is wrong or logins are paused */
	public synchronized String login(String password) {
		if (!enabled() || throttledUntil() != null) {
			return null;
		}
		if (password == null || !MessageDigest.isEqual(passwordHash, sha(password))) {
			if (++wrong >= MAX_WRONG) {
				// one person uses this app: counting per address would only help someone who can change addresses
				throttledUntil = clock.instant().plus(PAUSE);
				wrong = 0;
			}
			return null;
		}
		wrong = 0;
		byte[] bytes = new byte[16];
		random.nextBytes(bytes);
		String body = clock.instant().plus(SESSION_TTL).getEpochSecond() + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		return body + "." + sign(body);
	}

	public boolean valid(String token) {
		if (!enabled()) {
			return true;
		}
		if (token == null) {
			return false;
		}
		int last = token.lastIndexOf('.');
		int first = token.indexOf('.');
		if (first <= 0 || last <= first || loggedOut.contains(token)) {
			return false;
		}
		String body = token.substring(0, last);
		if (!MessageDigest.isEqual(sign(body).getBytes(StandardCharsets.US_ASCII),
				token.substring(last + 1).getBytes(StandardCharsets.US_ASCII))) {
			return false;
		}
		try {
			return Instant.ofEpochSecond(Long.parseLong(token.substring(0, first))).isAfter(clock.instant());
		}
		catch (NumberFormatException e) {
			return false;
		}
	}

	public void logout(String token) {
		// only a real session is remembered: logout is open to everyone, and the list must not grow from made-up values
		if (token != null && valid(token)) {
			loggedOut.add(token);
		}
	}

	private String sign(String body) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(signingKey, "HmacSHA256"));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
		}
		catch (java.security.GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	private static byte[] sha(String s) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
		}
		catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

}
