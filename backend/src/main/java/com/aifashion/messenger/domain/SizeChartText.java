package com.aifashion.messenger.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/** Korean chat lines for size charts: measurements in a fixed order, warning codes in plain words. */
public final class SizeChartText {

	private static final Map<String, String> NAMES = Map.of("LENGTH", "총장", "SHOULDER", "어깨", "CHEST", "가슴", "SLEEVE",
			"소매", "WAIST", "허리", "HIP", "엉덩이", "RISE", "밑위", "THIGH", "허벅지", "HEM", "밑단", "INSEAM", "인심");

	private static final List<String> ORDER = List.of("LENGTH", "SHOULDER", "CHEST", "SLEEVE", "WAIST", "HIP", "RISE",
			"THIGH", "HEM", "INSEAM");

	private SizeChartText() {
	}

	/** "총장 70 · 어깨 48 · 가슴 54.5" */
	public static String measurements(Map<String, Double> cm) {
		StringJoiner out = new StringJoiner(" · ");
		for (String key : ORDER) {
			Double v = cm.get(key);
			if (v != null) {
				out.add(NAMES.get(key) + " " + number(v));
			}
		}
		return out.toString();
	}

	/** One line per size: "M  총장 70 · 어깨 48" */
	public static String table(List<String> labels, List<Map<String, Double>> rows) {
		List<String> lines = new ArrayList<>();
		for (int i = 0; i < labels.size(); i++) {
			lines.add(labels.get(i) + "  " + measurements(rows.get(i)));
		}
		return String.join("\n", lines);
	}

	/** Warning codes from the analysis checks (S1–S6) as short reasons. */
	public static String warning(String code) {
		String[] parts = code.split(":", 3);
		String detail = parts.length > 2 ? parts[2] : "";
		return switch (parts[0]) {
			case "S1" -> "숫자가 이상해요 (" + readable(detail) + ")";
			case "S2" -> "큰 사이즈인데 숫자가 작아요 (" + readable(detail) + ")";
			case "S3" -> "읽은 항목이 너무 적어요";
			case "S4" -> "보내 준 사이즈(" + detail + ")가 표에 없어요";
			case "S5" -> "흐려서 확실하지 않은 칸이 있어요 (" + detail + ")";
			case "S6" -> "옷 종류와 표 항목이 안 맞아요";
			default -> code;
		};
	}

	private static String readable(String detail) {
		String out = detail;
		for (var e : NAMES.entrySet()) {
			out = out.replace(e.getKey(), e.getValue());
		}
		return out;
	}

	private static String number(double v) {
		return v == Math.rint(v) ? Long.toString((long) v) : Double.toString(v);
	}

}
