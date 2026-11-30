package com.aifashion.platform.web;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import org.springframework.web.bind.annotation.GetMapping;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every screen of the web app must open from a direct link or a refresh: its path has to be forwarded to index.html.
 * (2026-11-11: /explainers was added to the web routes but not here and answered 404.)
 */
class SpaRoutesTest {

	@Test
	void everyWebRouteIsForwardedToTheWebApp() throws Exception {
		String routes = Files.readString(Path.of("../web/src/app/routes.tsx"));
		Matcher m = Pattern.compile("path: '([^']+)'").matcher(routes);
		List<String> paths = new ArrayList<>();
		while (m.find()) {
			paths.add(m.group(1));
		}
		assertThat(paths).isNotEmpty();
		List<String> forwarded = Arrays.stream(SpaController.class.getDeclaredMethods())
			.filter(method -> method.isAnnotationPresent(GetMapping.class))
			.flatMap(method -> Arrays.stream(method.getAnnotation(GetMapping.class).value()))
			.toList();
		for (String path : paths) {
			if (path.equals("/")) {
				continue;
			}
			boolean covered = forwarded.stream().anyMatch(f -> f.equals(path)
					|| f.endsWith("/**") && path.startsWith(f.substring(0, f.length() - 3) + "/"));
			assertThat(covered).as("web route %s is forwarded by SpaController", path).isTrue();
		}
	}

}
