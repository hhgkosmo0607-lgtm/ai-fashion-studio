package com.aifashion.styling.adapter.out.ai;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import com.aifashion.styling.application.port.ClosetSuggester;
import com.aifashion.styling.domain.ClosetLook;
import com.aifashion.styling.domain.ClosetSet;
import com.aifashion.styling.domain.SelectionViolation;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.WardrobeSnapshot;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The closet prompt says what each kind of set needs, and the answer is read without trusting it. */
class CodexClosetSuggesterTest {

	final CodexClosetSuggester suggester = new CodexClosetSuggester(null, JsonMapper.builder().build(), "gpt-6-astra", Path.of("/tmp"));
	final UUID shirt = UUID.randomUUID();
	final UUID coat = UUID.randomUUID();
	final WardrobeSnapshot wardrobe = new WardrobeSnapshot(List.of(
			new WardrobeSnapshot.Entry(shirt, Slot.TOP, true, false, "셔츠", "white oxford shirt, cotton", null),
			new WardrobeSnapshot.Entry(coat, Slot.OUTER, false, false, "코트", "camel balmacaan coat, wool", null),
			new WardrobeSnapshot.Entry(UUID.randomUUID(), Slot.TOP, true, true, "보관", "archived knit", null)));

	@Test
	void thePromptCarriesTheClosetTheTaskAndWhatToAvoid() {
		String today = suggester.prompt(new ClosetSuggester.Request(ClosetSet.Kind.TODAY, null, wardrobe, null, "winter",
				"최저 -3°C (체감 -6°C), 최고 6°C, 비 확률 0%, 강수 0mm", List.of(List.of(shirt)), List.of()));
		assertThat(today).contains("What to wear TODAY", "Exactly 3 looks, all group OWNED", "SEASON: winter",
				"WEATHER: 최저 -3°C (체감 -6°C), 최고 6°C, 비 확률 0%, 강수 0mm",
				shirt + " | TOP | white oxford shirt", coat + " | OUTER | camel balmacaan coat, wool (wishlist)", "DO NOT REPEAT")
			.doesNotContain("archived knit", "{{");
		String onRequest = suggester.prompt(new ClosetSuggester.Request(ClosetSet.Kind.ON_REQUEST, coat, wardrobe, "출근룩", "spring",
				null, List.of(), List.of(new SelectionViolation(2, "NOT_OWNED", "코트 is on the wishlist"))));
		// no forecast: the season alone, said so
		assertThat(onRequest).contains("WEATHER: unknown, dress for the season","Exactly 3 looks of group OWNED (positions 1-3)", "positions 4-6",
				"BUILD EVERY LOOK AROUND garment " + coat, "BUY looks only", "WHAT THE PERSON ASKED FOR: 출근룩",
				"broke these rules", "NOT_OWNED").doesNotContain("DO NOT REPEAT", "{{");
		String pick = suggester.prompt(new ClosetSuggester.Request(ClosetSet.Kind.PICK, null, wardrobe, null, "autumn", null, List.of(),
				List.of()));
		assertThat(pick).contains("One item worth BUYING", "every look uses that same item");
	}

	@Test
	void theAnswerIsReadIntoLooks() {
		String answer = """
				{"looks": [
				  {"group": "OWNED", "position": 1, "title_ko": "화이트 셔츠", "why": "깔끔한 기본", "with_this": "",
				   "palette": [{"name_ko": "화이트", "hex": "#FFFFFF"}, {"name_ko": "잘못", "hex": "white"}],
				   "items": [{"slot": "TOP", "garment_id": "%s", "suggestion": null},
				             {"slot": "BOTTOM", "garment_id": "not-a-uuid", "suggestion": null}]},
				  {"group": "BUY", "position": 2, "title_ko": "카멜 포인트", "why": "따뜻한 톤", "with_this": "겨울 겉옷이 생김",
				   "palette": [],
				   "items": [{"slot": "TOP", "garment_id": "%s", "suggestion": null},
				             {"slot": "BOTTOM", "garment_id": null, "suggestion": {"description_ko": "차콜 울 팬츠",
				              "description_en": "charcoal wool trousers", "color_name_ko": "차콜", "hex": "#333333", "material": "wool"}}]}
				]}""".formatted(shirt, shirt);
		List<ClosetLook> looks = suggester.parse(answer, null);
		assertThat(looks).hasSize(2);
		// an id that is not an id is dropped (the policy then finds the look incomplete), a bad color too
		assertThat(looks.getFirst().items()).hasSize(1);
		assertThat(looks.getFirst().palette()).hasSize(1);
		assertThat(looks.get(1).group()).isEqualTo(ClosetLook.Group.BUY);
		assertThat(looks.get(1).withThis()).isEqualTo("겨울 겉옷이 생김");
		assertThat(looks.get(1).items().get(1).suggestion().descriptionKo()).isEqualTo("차콜 울 팬츠");
	}

}
