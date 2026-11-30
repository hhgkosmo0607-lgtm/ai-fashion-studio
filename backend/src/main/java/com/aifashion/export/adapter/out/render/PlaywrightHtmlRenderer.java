package com.aifashion.export.adapter.out.render;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.aifashion.export.application.port.HtmlRenderer;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.ScreenshotType;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Chromium via Playwright, inside the JVM. The page may only load from {@link #BASE}; every request there is answered
 * from the classpath (fonts, CSS) or from the given files, so rendering never touches the network.
 */
@Component
public class PlaywrightHtmlRenderer implements HtmlRenderer, DisposableBean {

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(PlaywrightHtmlRenderer.class);
	static final String BASE = "http://render.local/";

	private final String gateScript;
	private Playwright playwright;
	private Browser browser;

	public PlaywrightHtmlRenderer() {
		try {
			this.gateScript = new ClassPathResource("render/gate.js").getContentAsString(StandardCharsets.UTF_8);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private synchronized Browser browser() {
		if (browser != null && !browser.isConnected()) {
			close();
		}
		if (browser == null) {
			playwright = Playwright.create();
			browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
		}
		return browser;
	}

	/** Lets go of a browser that may already be dead; the next render starts a new one. */
	private void close() {
		try {
			browser.close();
		}
		catch (RuntimeException e) {
			log.debug("closing the browser failed", e);
		}
		try {
			playwright.close();
		}
		catch (RuntimeException e) {
			log.debug("closing Playwright failed", e);
		}
		browser = null;
		playwright = null;
	}

	/**
	 * Chromium can die (memory pressure, a crash in a page) while the app stays up. A render that fails with the
	 * browser gone is done once more on a fresh browser; a render that fails on a living browser is a real failure.
	 */
	@Override
	public synchronized Result render(String html, Map<String, Path> files, int width, int height, double scale,
			boolean transparent, String formatClass) {
		try {
			return renderOnce(html, files, width, height, scale, transparent, formatClass);
		}
		catch (com.microsoft.playwright.PlaywrightException e) {
			if (browser != null && browser.isConnected()) {
				throw e;
			}
			log.warn("the browser was gone, starting a new one: {}", e.getMessage());
			if (browser != null) {
				close();
			}
			return renderOnce(html, files, width, height, scale, transparent, formatClass);
		}
	}

	private Result renderOnce(String html, Map<String, Path> files, int width, int height, double scale,
			boolean transparent, String formatClass) {
		try (BrowserContext ctx = browser().newContext(new Browser.NewContextOptions().setViewportSize(width, height)
			.setDeviceScaleFactor(scale)
			.setColorScheme(com.microsoft.playwright.options.ColorScheme.LIGHT))) {
			ctx.route("**/*", route -> {
				String url = route.request().url();
				if (!url.startsWith(BASE)) {
					route.abort();
					return;
				}
				String path = url.substring(BASE.length()).split("\\?")[0];
				byte[] body = path.isEmpty() ? html.getBytes(StandardCharsets.UTF_8) : read(path, files);
				if (body == null) {
					route.fulfill(new com.microsoft.playwright.Route.FulfillOptions().setStatus(404));
					return;
				}
				route.fulfill(new com.microsoft.playwright.Route.FulfillOptions().setStatus(200)
					.setContentType(contentType(path))
					.setBodyBytes(body));
			});
			Page page = ctx.newPage();
			page.navigate(BASE);
			page.evaluate("document.fonts.ready");
			page.waitForFunction("Array.from(document.images).every(i => i.complete)");
			@SuppressWarnings("unchecked")
			List<Map<String, Object>> raw = (List<Map<String, Object>>) page.evaluate(gateScript, formatClass);
			List<String> problems = new ArrayList<>();
			raw.forEach(p -> problems.add(p.get("code") + ": " + p.get("detail")));
			byte[] png = page.screenshot(new Page.ScreenshotOptions().setType(ScreenshotType.PNG)
				.setOmitBackground(transparent)
				.setFullPage(false));
			return new Result(png, problems);
		}
	}

	private static byte[] read(String path, Map<String, Path> files) {
		try {
			Path file = files.get(path);
			if (file != null) {
				return Files.readAllBytes(file);
			}
			if (path.contains("..")) {
				return null;
			}
			var resource = new ClassPathResource("render/" + path);
			return resource.exists() ? resource.getContentAsByteArray() : null;
		}
		catch (IOException e) {
			return null;
		}
	}

	private static String contentType(String path) {
		if (path.endsWith(".css")) {
			return "text/css";
		}
		if (path.endsWith(".woff2")) {
			return "font/woff2";
		}
		if (path.endsWith(".png")) {
			return "image/png";
		}
		if (path.endsWith(".jpg")) {
			return "image/jpeg";
		}
		return "text/html; charset=utf-8";
	}

	@Override
	public synchronized void destroy() {
		if (browser != null) {
			close();
		}
	}

}
