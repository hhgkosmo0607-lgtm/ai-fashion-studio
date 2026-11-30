package com.aifashion.export.adapter.out.render;

import java.util.List;
import com.aifashion.explainer.api.ManuscriptView;

/** Fixed geometry keeps identical weave inputs byte-for-byte reproducible. */
public final class DiagramRenderer {
	public String weave(String preset) {
		StringBuilder svg = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 600 600\" role=\"img\">");
		for (int y = 0; y < 12; y++) {
			int r = 11 - y;
			for (int c = 0; c < 12; c++) {
				svg.append("<rect x=\"").append(c * 50).append("\" y=\"").append(y * 50)
					.append("\" width=\"50\" height=\"50\" fill=\"")
					.append(over(preset, r, c) ? "var(--cocoa)" : "var(--paper)")
					.append("\" stroke=\"#cdbfae\" stroke-width=\"1\"/>");
			}
		}
		return svg.append("</svg>").toString();
	}

	public boolean over(String preset, int r, int c) {
		return switch (preset) {
			case "plain-1-1-v1" -> Math.floorMod(r + c, 2) == 0;
			case "twill-2-2-v1" -> Math.floorMod(c - r, 4) < 2;
			case "satin-5-v1" -> Math.floorMod(c - 2 * r, 5) == 0;
			case "herringbone-2-2-v1" -> c / 6 % 2 == 0
					? Math.floorMod(c - r, 4) < 2 : Math.floorMod(c + r, 4) >= 2;
			default -> throw new IllegalArgumentException("Unknown weave preset: " + preset);
		};
	}

	public String compare(List<String> columns, List<ManuscriptView.Row> rows) {
		StringBuilder html = new StringBuilder("<table class=\"comparison\"><thead><tr><th></th>");
		columns.forEach(c -> html.append("<th class=\"t\">").append(escape(c)).append("</th>"));
		html.append("</tr></thead><tbody>");
		for (var row : rows) {
			html.append("<tr><th class=\"t\">").append(escape(row.label())).append("</th>");
			row.cells().forEach(c -> html.append("<td class=\"t\">").append(escape(c)).append("</td>"));
			html.append("</tr>");
		}
		return html.append("</tbody></table>").toString();
	}

	public String steps(List<ManuscriptView.Step> steps) {
		StringBuilder html = new StringBuilder("<ol class=\"steps\">");
		for (int i = 0; i < steps.size(); i++) {
			var step = steps.get(i);
			html.append("<li><span class=\"t step-number\">").append(i + 1)
					.append("</span><div><strong class=\"t\">").append(escape(step.label()))
					.append("</strong><p class=\"t\">").append(escape(step.detail())).append("</p></div></li>");
		}
		return html.append("</ol>").toString();
	}

	private static String escape(String value) {
		return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
				.replace("\"", "&quot;").replace("'", "&#39;");
	}
}
