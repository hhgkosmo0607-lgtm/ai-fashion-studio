package com.aifashion.messenger.domain;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The daily track's review rules (docs/TRACKS.md §2). */
class AutoReviewTest {

	private static AutoReview.Item sentence(String id, String verdict, String suggestion) {
		return new AutoReview.Item(id, verdict, suggestion, true, false, false);
	}

	@Test
	void shortSuggestionIsAppliedLongOneRemovesTheLine() {
		var actions = AutoReview.decide(List.of(sentence("a", "CHECK", "칼라·소맷단·밑단에 각각 들어간 골지"),
				sentence("b", "CHECK", "가죽 부츠는 케어 라벨과 제조사 관리 지침을 따르고 가죽 종류와 마감에 맞는 방법으로 관리하세요."),
				sentence("c", "CHECK", null)));
		assertThat(actions).containsExactly(new AutoReview.Rewrite("a", "칼라·소맷단·밑단에 각각 들어간 골지"), new AutoReview.Delete("b"),
				new AutoReview.Delete("c"));
		assertThat(AutoReview.stops(actions)).isFalse();
	}

	@Test
	void onlyLineOfAPageAndNonSentencesAreKept() {
		var actions = AutoReview.decide(List.of(new AutoReview.Item("s03-1", "CHECK", null, true, false, true),
				new AutoReview.Item("s04-t", "CHECK", "다른 제목", false, false, false),
				new AutoReview.Item("s13-1", null, null, true, false, false), new AutoReview.Item("cap", "OK", null, false, false, false)));
		assertThat(actions).allMatch(AutoReview.Keep.class::isInstance);
	}

	@Test
	void wrongStopsThePieceExceptTheMythLine() {
		assertThat(AutoReview.decide(List.of(new AutoReview.Item("s06-1", "WRONG", null, true, true, false))))
			.containsExactly(new AutoReview.Keep("s06-1"));
		var actions = AutoReview.decide(List.of(sentence("s02-1", "WRONG", "고친 문장")));
		assertThat(AutoReview.stops(actions)).isTrue();
	}
}
