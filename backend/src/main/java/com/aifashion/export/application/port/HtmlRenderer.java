package com.aifashion.export.application.port;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Port to a headless browser. The same HTML the phone previews is what gets rendered (ARCHITECTURE §3.3).
 */
public interface HtmlRenderer {

	/**
	 * @param files URL path (under the page's base) → local file, e.g. "assets/123.png" → /tmp/x.png
	 * @param scale device pixel ratio; 2 for the reel's photo layer so the slow zoom stays sharp
	 */
	Result render(String html, Map<String, Path> files, int width, int height, double scale, boolean transparent,
			String formatClass);

	record Result(byte[] png, List<String> problems) {
	}

}
