package com.aifashion.quality.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.aifashion.quality.api.EvaluationResult.Score;
import com.aifashion.quality.api.Verdict;

/**
 * QUALITY-GATES §3.11 (criteria version qg-1.0): any HARD failure fails the image; otherwise the weighted SOFT average
 * decides. Thresholds are drafts and will be tuned against the user's own verdicts.
 */
public final class VerdictPolicy {

	public static final String VERSION = "qg-1.0";

	static final double PASS_SOFT = 3.8;
	static final double FAIL_SOFT = 2.8;
	static final double DE_PASS = 10;
	static final double DE_FAIL = 15;
	static final double IDENTITY_PASS = 4;
	static final double FEET_MAX = 0.95;
	static final double HEAD_MIN = 0.02;

	public record Outcome(Verdict verdict, double softScore, Map<String, Score> scores) {
	}

	/**
	 * @param deltaE CIEDE2000 between the measured anchor color and the confirmed one; null if it could not be measured
	 */
	public Outcome decide(JudgeReading r, Double deltaE, boolean fullBody) {
		Map<String, Score> s = new LinkedHashMap<>();
		boolean warn = false;

		// C1 color (HARD with a WARN band)
		if (deltaE == null) {
			s.put("C1", new Score(0, DE_FAIL, true, true, "색을 측정하지 못함 (의류 위치 미검출 또는 확정 색 없음)"));
			warn = true;
		}
		else {
			boolean ok = deltaE <= DE_FAIL;
			warn |= deltaE > DE_PASS && ok;
			s.put("C1", new Score(round(deltaE), DE_FAIL, true, ok, "ΔE00 " + round(deltaE)));
		}

		// C2 details: the first two confirmed details are treated as HARD (the most identifying ones), the rest SOFT
		List<Boolean> checks = r.detailChecks();
		boolean hardDetails = checks.stream().limit(2).allMatch(Boolean::booleanValue);
		long softPassed = checks.stream().skip(2).filter(Boolean::booleanValue).count();
		long softTotal = Math.max(0, checks.size() - 2);
		double c2Ratio = softTotal == 0 ? 1 : (double) softPassed / softTotal;
		// only the HARD details can fail the image; the SOFT ratio feeds the weighted score
		s.put("C2", new Score(round(c2Ratio * 5), 5, true, hardDetails,
				checks.stream().filter(Boolean::booleanValue).count() + "/" + checks.size() + " 디테일 일치"));

		s.put("C3", new Score(r.texture(), 5, false, r.texture() >= 3.5, "질감"));
		s.put("M1", new Score(r.identity(), 5, true, r.identity() >= IDENTITY_PASS, "같은 모델"));
		boolean bodyOk = !"clear".equals(r.bodyErrors());
		warn |= "ambiguous".equals(r.bodyErrors());
		s.put("M2", new Score(bodyOk ? 5 : 0, 5, true, bodyOk, "손·신체 오류: " + r.bodyErrors()));
		s.put("S1", new Score(r.naturalness(), 5, false, r.naturalness() >= 3.5, "착장 자연스러움"));
		s.put("S2", new Score(r.background(), 5, false, r.background() >= 3.5, "배경·조명"));
		s.put("S3", new Score(r.aesthetic(), 5, false, r.aesthetic() >= 3.5, "에디토리얼 완성도"));
		s.put("T0", new Score(r.textInImage() ? 0 : 5, 5, true, !r.textInImage(), r.textInImage() ? "글자·로고 있음" : "글자 없음"));
		if (fullBody) {
			boolean crop = r.personBox() != null && r.personBox().y0() >= HEAD_MIN && r.personBox().y1() <= FEET_MAX;
			s.put("K1", new Score(crop ? 5 : 0, 5, true, crop,
					r.personBox() == null ? "인물 위치 미검출" : "머리 " + pct(r.personBox().y0()) + ", 발 " + pct(r.personBox().y1())));
		}

		double soft = c2Ratio * 5 * 0.20 + r.texture() * 0.15 + r.naturalness() * 0.15 + r.background() * 0.15
				+ r.aesthetic() * 0.35;
		boolean hardFailed = s.values().stream().anyMatch(sc -> sc.hard() && !sc.passed());
		Verdict verdict;
		if (hardFailed || soft < FAIL_SOFT) {
			verdict = Verdict.FAIL;
		}
		else if (warn || soft < PASS_SOFT) {
			verdict = Verdict.WARN;
		}
		else {
			verdict = Verdict.PASS;
		}
		return new Outcome(verdict, round(soft), s);
	}

	private static double round(double v) {
		return Math.round(v * 10) / 10.0;
	}

	private static String pct(double v) {
		return Math.round(v * 100) + "%";
	}

}
