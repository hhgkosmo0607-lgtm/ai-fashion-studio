package com.aifashion.messenger.application;

import java.util.List;

import com.aifashion.messenger.application.port.TopicPool.Lane;
import com.aifashion.messenger.application.port.TopicSuggester.Suggestion;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TopicSuggestionsTest {

	@Test
	void keepsNewTitlesOfAUsableLengthAndAtMostThreePerLane() {
		List<String> known = List.of("청바지의 구리 리벳은 왜 달려 있을까", "치노 팬츠의 유래와 고르는 법");
		var usable = TopicSuggestions.usable(List.of(
				new Suggestion(Lane.CURIOSITY, "청바지의 구리 리벳은 왜 달려있을까?"), // known, spaced differently
				new Suggestion(Lane.HISTORY, "  로퍼의   종류와 고르는 법 "),
				new Suggestion(Lane.HISTORY, "로퍼의 종류와 고르는 법"), // twice in one answer
				new Suggestion(Lane.HISTORY, "셔츠"), // too short to be a title
				new Suggestion(Lane.OUTFIT, "가".repeat(61)),
				new Suggestion(Lane.OUTFIT, "베이지 치노와 어울리는 신발 세 가지"),
				new Suggestion(Lane.OUTFIT, "회색 울 바지를 캐주얼하게 입는 법"),
				new Suggestion(Lane.OUTFIT, "데님 셔츠를 겉옷처럼 입는 코디"),
				new Suggestion(Lane.OUTFIT, "네 번째 코디 주제는 넘친다")), known);
		assertThat(usable).containsExactly(new Suggestion(Lane.HISTORY, "로퍼의 종류와 고르는 법"),
				new Suggestion(Lane.OUTFIT, "베이지 치노와 어울리는 신발 세 가지"),
				new Suggestion(Lane.OUTFIT, "회색 울 바지를 캐주얼하게 입는 법"),
				new Suggestion(Lane.OUTFIT, "데님 셔츠를 겉옷처럼 입는 코디"));
	}

}
