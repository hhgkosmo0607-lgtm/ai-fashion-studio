package com.aifashion.quality.domain;

import java.util.List;

import com.aifashion.platform.image.NormalizedBox;
import com.aifashion.quality.api.Verdict;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VerdictPolicyTest {

	private final VerdictPolicy policy = new VerdictPolicy();

	private static JudgeReading reading(double aesthetic, String body, boolean text, double identity, NormalizedBox person) {
		return new JudgeReading(new NormalizedBox(0.3, 0.2, 0.7, 0.7), person, List.of(true, true, true, true, false), 4.5, identity,
				body, 4.5, 4.5, aesthetic, text, "좋음", List.of());
	}

	private static final NormalizedBox GOOD_FRAME = new NormalizedBox(0.3, 0.05, 0.7, 0.88);

	@Test
	void goodImagePasses() {
		var o = policy.decide(reading(4.5, "none", false, 5, GOOD_FRAME), 6.0, true);
		assertThat(o.verdict()).isEqualTo(Verdict.PASS);
		assertThat(o.softScore()).isGreaterThanOrEqualTo(3.8);
	}

	@Test
	void textInImageAlwaysFails() {
		assertThat(policy.decide(reading(5, "none", true, 5, GOOD_FRAME), 6.0, true).verdict()).isEqualTo(Verdict.FAIL);
	}

	@Test
	void clearBodyErrorFailsAmbiguousWarns() {
		assertThat(policy.decide(reading(5, "clear", false, 5, GOOD_FRAME), 6.0, true).verdict()).isEqualTo(Verdict.FAIL);
		assertThat(policy.decide(reading(5, "ambiguous", false, 5, GOOD_FRAME), 6.0, true).verdict()).isEqualTo(Verdict.WARN);
	}

	@Test
	void colorBands() {
		assertThat(policy.decide(reading(5, "none", false, 5, GOOD_FRAME), 12.0, true).verdict()).isEqualTo(Verdict.WARN);
		assertThat(policy.decide(reading(5, "none", false, 5, GOOD_FRAME), 16.0, true).verdict()).isEqualTo(Verdict.FAIL);
	}

	@Test
	void differentPersonFails() {
		assertThat(policy.decide(reading(5, "none", false, 3, GOOD_FRAME), 6.0, true).verdict()).isEqualTo(Verdict.FAIL);
	}

	@Test
	void feetAtTheBottomEdgeFailTheCropCheckButNotForACover() {
		var feetCut = new NormalizedBox(0.3, 0.05, 0.7, 0.99);
		assertThat(policy.decide(reading(5, "none", false, 5, feetCut), 6.0, true).verdict()).isEqualTo(Verdict.FAIL);
		assertThat(policy.decide(reading(5, "none", false, 5, feetCut), 6.0, false).verdict()).isEqualTo(Verdict.PASS);
	}

	@Test
	void missingAKeyDetailFails() {
		var r = new JudgeReading(new NormalizedBox(0.3, 0.2, 0.7, 0.7), GOOD_FRAME, List.of(false, true, true), 5, 5, "none", 5, 5, 5,
				false, "", List.of());
		assertThat(policy.decide(r, 6.0, true).verdict()).isEqualTo(Verdict.FAIL);
	}

	@Test
	void stockPhotoLookWarns() {
		assertThat(policy.decide(reading(2.5, "none", false, 5, GOOD_FRAME), 6.0, true).verdict()).isEqualTo(Verdict.WARN);
	}

}
