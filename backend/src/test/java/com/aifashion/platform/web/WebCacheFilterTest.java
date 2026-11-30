package com.aifashion.platform.web;

import org.junit.jupiter.api.Test;

import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class WebCacheFilterTest {

	private String cacheControl(String path) throws Exception {
		var response = new MockHttpServletResponse();
		new WebCacheFilter().doFilter(new MockHttpServletRequest("GET", path), response, new MockFilterChain());
		return response.getHeader("Cache-Control");
	}

	@Test
	void pagesAreRevalidatedHashedAssetsAreKeptAndTheApiIsLeftAlone() throws Exception {
		assertThat(cacheControl("/")).isEqualTo("no-cache");
		assertThat(cacheControl("/index.html")).isEqualTo("no-cache");
		assertThat(cacheControl("/explainers/abc")).isEqualTo("no-cache");
		assertThat(cacheControl("/assets/index-CyhxJM1T.js")).contains("immutable");
		assertThat(cacheControl("/api/v1/lookbooks")).isNull();
	}

}
