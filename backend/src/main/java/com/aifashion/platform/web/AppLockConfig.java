package com.aifashion.platform.web;

import java.io.IOException;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.RequestPath;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration(proxyBeanMethods = false)
class AppLockConfig {

	/** Empty password (tests, local dev) leaves the app open; set APP_PASSWORD before exposing it to phones. */
	@Bean
	AppLock appLock(@Value("${app.security.password:}") String password, @Value("${app.storage.root}") String root, Clock clock) {
		if (password == null || password.isBlank()) {
			return new AppLock(null, null, clock);
		}
		return new AppLock(password, AppLock.loadSecret(java.nio.file.Path.of(root, "session.secret")), clock);
	}

	@Bean
	FilterRegistrationBean<OncePerRequestFilter> appLockFilter(AppLock lock) {
		var filter = new OncePerRequestFilter() {
			@Override
			protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
					throws ServletException, IOException {
				if (open(request.getRequestURI()) || lock.valid(token(request))) {
					chain.doFilter(request, response);
					return;
				}
				response.setStatus(401);
				response.setContentType("application/problem+json");
				response.getWriter().write("{\"title\":\"LOCKED\",\"code\":\"LOCKED\",\"status\":401,\"detail\":\"password required\"}");
			}
		};
		var registration = new FilterRegistrationBean<OncePerRequestFilter>(filter);
		registration.addUrlPatterns("/*");
		registration.setOrder(0);
		return registration;
	}

	/**
	 * Other origins that may call the API from a browser. Empty unless set: the web app is served from this server and
	 * the phone app is not a browser. Used on a development Mac to preview the phone app in a browser (Expo web), which
	 * runs on its own port. Only the bearer token is accepted across origins, never the cookie (no credentials).
	 */
	@Bean
	FilterRegistrationBean<OncePerRequestFilter> devCorsFilter(@Value("${app.security.allowed-origins:}") List<String> origins) {
		var allowed = origins.stream().map(String::strip).filter(o -> !o.isEmpty()).toList();
		var filter = new OncePerRequestFilter() {
			@Override
			protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
					throws ServletException, IOException {
				String origin = request.getHeader("Origin");
				if (origin != null && allowed.contains(origin)) {
					response.setHeader("Access-Control-Allow-Origin", origin);
					response.setHeader("Vary", "Origin");
					response.setHeader("Access-Control-Allow-Headers", "Authorization, Content-Type");
					response.setHeader("Access-Control-Allow-Methods", "GET, POST, PATCH, DELETE");
					if ("OPTIONS".equals(request.getMethod())) {
						response.setStatus(204);
						return;
					}
				}
				chain.doFilter(request, response);
			}
		};
		var registration = new FilterRegistrationBean<OncePerRequestFilter>(filter);
		registration.addUrlPatterns("/api/*");
		registration.setOrder(-1);
		return registration;
	}

	/** Everything the server answers itself is locked; only the web app's own files, login and the health probe are open. */
	private static final java.util.Set<String> LOCKED_ROOTS = java.util.Set.of("api", "v3", "swagger-ui", "swagger-ui.html", "actuator");

	/**
	 * Decides on the path the way Spring matches it, not on the raw text: segments are percent-decoded and their
	 * {@code ;parameters} dropped first. Comparing the raw address let {@code /api;x/v1/...} and {@code /%61pi/v1/...}
	 * through to the controllers without a session (found 2026-11-27).
	 */
	static boolean open(String rawUri) {
		List<String> segments = new java.util.ArrayList<>();
		for (PathContainer.Element element : RequestPath.parse(rawUri, null).pathWithinApplication().elements()) {
			if (element instanceof PathContainer.PathSegment segment) {
				segments.add(segment.valueToMatch());
			}
		}
		if (segments.isEmpty() || !LOCKED_ROOTS.contains(segments.getFirst().toLowerCase(java.util.Locale.ROOT))) {
			return true;
		}
		if (segments.contains("..") || segments.contains(".")) {
			return false;
		}
		String path = "/" + String.join("/", segments);
		return path.startsWith("/api/v1/auth/") || path.equals("/actuator/health");
	}

	/** The session token: the browser sends it as a cookie, the phone app as {@code Authorization: Bearer}. */
	static String token(HttpServletRequest request) {
		String header = request.getHeader("Authorization");
		if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
			return header.substring(7).strip();
		}
		Cookie[] cookies = request.getCookies();
		return cookies == null ? null : Arrays.stream(cookies)
			.filter(c -> AppLock.COOKIE.equals(c.getName()))
			.map(Cookie::getValue)
			.findFirst()
			.orElse(null);
	}

}
