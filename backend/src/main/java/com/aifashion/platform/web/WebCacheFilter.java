package com.aifashion.platform.web;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * After an update the browser must load the new web app at once. The page itself (index.html, every screen path) is
 * always revalidated; the built files under /assets/ carry a content hash in their name, so they can be kept for good.
 * (2026-11-12: without a header the browser reused an old index.html and showed an old screen after a restart.)
 */
@Component
class WebCacheFilter extends OncePerRequestFilter {

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String path = request.getRequestURI();
		if (path.startsWith("/assets/")) {
			response.setHeader("Cache-Control", "public, max-age=31536000, immutable");
		}
		else if (!path.startsWith("/api/")) {
			response.setHeader("Cache-Control", "no-cache");
		}
		chain.doFilter(request, response);
	}

}
