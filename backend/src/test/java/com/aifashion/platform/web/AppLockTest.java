package com.aifashion.platform.web;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AppLockTest {

	static final byte[] SECRET = new byte[32];


	@Test
	void openWithoutPassword() {
		var lock = new AppLock("", null, Clock.systemUTC());
		assertThat(lock.enabled()).isFalse();
		assertThat(lock.valid(null)).isTrue();
	}

	@Test
	void rightPasswordGivesASessionWrongDoesNot() {
		var lock = new AppLock("s3cret", SECRET, Clock.systemUTC());
		assertThat(lock.login("nope")).isNull();
		String token = lock.login("s3cret");
		assertThat(lock.valid(token)).isTrue();
		assertThat(lock.valid("forged")).isFalse();
		lock.logout(token);
		assertThat(lock.valid(token)).isFalse();
	}

	@Test
	void sessionsExpire() {
		var start = Instant.parse("2026-11-04T00:00:00Z");
		var lock = new AppLock("pw", SECRET, Clock.fixed(start, ZoneOffset.UTC));
		String token = lock.login("pw");
		var later = new AppLock("pw", SECRET, Clock.fixed(start.plus(AppLock.SESSION_TTL).plusSeconds(1), ZoneOffset.UTC));
		assertThat(later.valid(token)).isFalse();
	}


	@org.junit.jupiter.api.Test
	void sessionsSurviveARestartButNotAPasswordChange() {
		var clock = java.time.Clock.fixed(java.time.Instant.parse("2026-11-11T00:00:00Z"), java.time.ZoneOffset.UTC);
		String token = new AppLock("pw", SECRET, clock).login("pw");
		// a new AppLock is what a restart creates
		org.assertj.core.api.Assertions.assertThat(new AppLock("pw", SECRET, clock).valid(token)).isTrue();
		org.assertj.core.api.Assertions.assertThat(new AppLock("other", SECRET, clock).valid(token)).isFalse();
		var later = java.time.Clock.offset(clock, AppLock.SESSION_TTL.plusMinutes(1));
		org.assertj.core.api.Assertions.assertThat(new AppLock("pw", SECRET, later).valid(token)).isFalse();
		org.assertj.core.api.Assertions.assertThat(new AppLock("pw", SECRET, clock).valid(token.substring(0, token.length() - 2) + "xx")).isFalse();
	}

	@Test
	void fiveWrongPasswordsPauseEveryLoginForFiveMinutes() {
		var now = new java.util.concurrent.atomic.AtomicReference<>(Instant.parse("2026-11-26T00:00:00Z"));
		var clock = new Clock() {
			@Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
			@Override public Clock withZone(java.time.ZoneId zone) { return this; }
			@Override public Instant instant() { return now.get(); }
		};
		var lock = new AppLock("pw", SECRET, clock);
		String before = lock.login("pw");
		for (int i = 0; i < AppLock.MAX_WRONG - 1; i++) {
			assertThat(lock.login("nope")).isNull();
		}
		assertThat(lock.throttledUntil()).isNull();
		assertThat(lock.login("nope")).isNull();

		assertThat(lock.throttledUntil()).isEqualTo(now.get().plus(AppLock.PAUSE));
		assertThat(lock.login("pw")).as("the right password waits too").isNull();
		assertThat(lock.valid(before)).as("someone already in stays in").isTrue();

		now.set(now.get().plus(AppLock.PAUSE).plusSeconds(1));
		assertThat(lock.throttledUntil()).isNull();
		assertThat(lock.login("pw")).isNotNull();
	}

	@Test
	void aRightPasswordStartsTheCountAgain() {
		var lock = new AppLock("pw", SECRET, Clock.systemUTC());
		for (int round = 0; round < 3; round++) {
			for (int i = 0; i < AppLock.MAX_WRONG - 1; i++) {
				lock.login("nope");
			}
			assertThat(lock.login("pw")).isNotNull();
		}
	}


	/** A cookie signed with another Mac's secret is not valid here, and the secret file is made once and reused. */
	@Test
	void theSecretFileTakesPartInTheSignature(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
		var clock = Clock.systemUTC();
		byte[] first = AppLock.loadSecret(dir.resolve("session.secret"));
		org.assertj.core.api.Assertions.assertThat(AppLock.loadSecret(dir.resolve("session.secret"))).isEqualTo(first);
		String token = new AppLock("pw", first, clock).login("pw");
		org.assertj.core.api.Assertions.assertThat(new AppLock("pw", first, clock).valid(token)).isTrue();
		org.assertj.core.api.Assertions.assertThat(new AppLock("pw", new byte[32], clock).valid(token)).isFalse();
	}
}
