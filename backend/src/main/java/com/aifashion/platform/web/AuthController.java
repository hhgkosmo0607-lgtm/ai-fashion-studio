package com.aifashion.platform.web;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

	private final AppLock lock;

	AuthController(AppLock lock) {
		this.lock = lock;
	}

	record Status(boolean locked, boolean loggedIn) {
	}

	@GetMapping("/status")
	Status status(HttpServletRequest request) {
		return new Status(lock.enabled(), lock.valid(AppLockConfig.token(request)));
	}

	record Login(String password) {
	}

	@PostMapping("/login")
	ResponseEntity<Status> login(@RequestBody Login body, HttpServletRequest request) {
		String token = lock.login(body.password());
		if (token == null) {
			// 429 while logins are paused, so the lock screen can say why the right password does not open it either
			return ResponseEntity.status(lock.throttledUntil() != null ? 429 : 401).body(new Status(lock.enabled(), false));
		}
		// Secure only over HTTPS (tailscale serve); plain http on the Mac itself must still work
		ResponseCookie cookie = ResponseCookie.from(AppLock.COOKIE, token)
			.httpOnly(true)
			.secure(request.isSecure() || "https".equals(request.getHeader("X-Forwarded-Proto")))
			.sameSite("Strict")
			.path("/")
			.maxAge(AppLock.SESSION_TTL)
			.build();
		return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()).body(new Status(true, true));
	}

	record AppSession(String token) {
	}

	/**
	 * Login for the phone app: the same password and the same 30-day token as the browser, handed back in the body
	 * so the app can keep it in the phone's secure storage and send it as {@code Authorization: Bearer}. When the app
	 * has no password set the token is empty and nothing needs to be sent.
	 */
	@PostMapping("/app-login")
	ResponseEntity<AppSession> appLogin(@RequestBody Login body) {
		if (!lock.enabled()) {
			return ResponseEntity.ok(new AppSession(""));
		}
		String token = lock.login(body.password());
		if (token == null) {
			return ResponseEntity.status(lock.throttledUntil() != null ? 429 : 401).build();
		}
		return ResponseEntity.ok(new AppSession(token));
	}

	@PostMapping("/logout")
	ResponseEntity<Status> logout(HttpServletRequest request) {
		lock.logout(AppLockConfig.token(request));
		ResponseCookie cookie = ResponseCookie.from(AppLock.COOKIE, "").path("/").maxAge(0).build();
		return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()).body(new Status(lock.enabled(), false));
	}

}
