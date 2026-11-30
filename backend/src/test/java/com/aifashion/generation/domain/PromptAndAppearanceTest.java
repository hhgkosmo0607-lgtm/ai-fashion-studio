package com.aifashion.generation.domain;

import java.util.List;

import com.aifashion.platform.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PromptAndAppearanceTest {

	private final PromptBuilder prompts = new PromptBuilder();
	private final PromptBuilder.AnchorBrief coat = new PromptBuilder.AnchorBrief("OUTER", "long suede coat", "chocolate brown",
			"#382B25", "suede", "solid", List.of("point collar", "raglan sleeves"));

	@Test
	void m3NoEthnicOrCelebrityWords() {
		assertThatThrownBy(() -> new AppearanceSpec(Presentation.MALE, "late twenties", "black hair", "slim",
				"looks like a famous actor")).isInstanceOf(DomainException.class);
		assertThatThrownBy(() -> new AppearanceSpec(Presentation.FEMALE, "late twenties", "black hair", "slim",
				"Korean features")).isInstanceOf(DomainException.class);
	}

	@Test
	void randomAppearanceIsValidAndReproducible() {
		assertThat(AppearanceSpec.random(Presentation.MALE, 42)).isEqualTo(AppearanceSpec.random(Presentation.MALE, 42));
		assertThat(AppearanceSpec.random(Presentation.FEMALE, 7).describe()).startsWith("a woman in her");
	}

	@Test
	void outfitPromptCarriesThePhaseZeroRules() {
		var look = new PromptBuilder.LookBrief(1, "Burgundy Depth", List.of("top: burgundy cashmere turtleneck (#6B1E2E)"),
				List.of("chocolate brown", "burgundy"));
		String text = prompts.outfit(look, coat, "stone arcades", "gpt-6-sol", "look.png", List.of("keep hands in pockets"))
			.text();
		assertThat(text).contains("EDIT mode", "Image 1", "Image 2", "Do NOT keep the original background", "88%",
				"No text", "raglan sleeves", "#382B25", "burgundy cashmere turtleneck", "keep hands in pockets",
				"Do not read any files or skills");
	}

	@Test
	void posesDifferPerLookAndHashIsStable() {
		var a = prompts.outfit(new PromptBuilder.LookBrief(1, "A", List.of(), List.of()), coat, "s", "m", "f.png", List.of());
		var b = prompts.outfit(new PromptBuilder.LookBrief(2, "A", List.of(), List.of()), coat, "s", "m", "f.png", List.of());
		assertThat(a.text()).isNotEqualTo(b.text());
		assertThat(a.hash()).isEqualTo(prompts.outfit(new PromptBuilder.LookBrief(1, "A", List.of(), List.of()), coat, "s", "m",
				"f.png", List.of()).hash());
	}


	/** A knit or a pair of trousers as the hero: no coat gestures, and the cover shows the whole garment. */
	@Test
	void promptsFollowTheHeroGarmentsCategory() {
		var knit = new PromptBuilder.AnchorBrief("TOP", "crewneck knit", "oatmeal", "#D8CBB3", "wool", "solid", List.of("ribbed hem"));
		var trousers = new PromptBuilder.AnchorBrief("BOTTOM", "pleated trousers", "grey", "#777777", "wool", "solid", List.of());
		for (int position = 1; position <= 6; position++) {
			var look = new PromptBuilder.LookBrief(position, "Look", List.of(), List.of("oatmeal"));
			assertThat(prompts.outfit(look, knit, "stone arcades", "m", "look.png", List.of()).text()).doesNotContain("coat");
		}
		assertThat(prompts.cover(knit, "stone arcades", "m", "cover.png").text()).doesNotContain("coat");
		assertThat(prompts.cover(trousers, "stone arcades", "m", "cover.png").text()).contains("from head to shoes");
		assertThat(prompts.cover(coat, "stone arcades", "m", "cover.png").text()).contains("coat collar");
	}

	@Test
	void womenAreNeverDescribedAsCleanShaven() {
		for (long seed = 0; seed < 60; seed++) {
			assertThat(AppearanceSpec.random(Presentation.FEMALE, seed).describe()).doesNotContain("shaven");
		}
	}
}
