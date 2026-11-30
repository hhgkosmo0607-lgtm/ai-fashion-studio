package com.aifashion.explainer.domain;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** The three E11 trial manuscripts (real gpt-6-sol output) pass every structure rule, and every item gets an id. */
public class SampleManuscriptsTest {

	@ParameterizedTest
	@ValueSource(strings = { "twill-herringbone-v2", "suede", "balmacaan" })
	void trialManuscriptsAreValid(String name) throws Exception {
		Manuscript m = read(name);
		assertThat(m.problems()).isEmpty();
		assertThat(m.slides().size()).isBetween(13, 14);
		// the verifier was asked about exactly these ids in E11; its answers must map back onto them
		JsonNode report = json("/explainer/" + name + ".verify.json");
		List<String> answered = new ArrayList<>();
		report.path("findings").forEach(f -> answered.add(f.path("id").asString()));
		assertThat(m.items().keySet()).containsAll(answered);
	}

	/** A v5 piece: a genre, labels, photos on most pages, a timeline and a swatch page. */
	@org.junit.jupiter.api.Test
	void imageLedManuscriptIsValid() throws Exception {
		Manuscript m = read("flight-jacket-v5");
		assertThat(m.problems()).isEmpty();
		assertThat(m.genre()).isEqualTo(Genre.MILITARY);
		assertThat(m.photoCount()).isEqualTo(10);
		assertThat(m.caption()).contains("#항공점퍼");
		assertThat(m.items()).containsKey(Manuscript.CAPTION_ITEM);
		assertThat(m.items()).containsKeys("s03-st1", "s09-r2c1").containsEntry("s09-r2c1", "RESCUE ORANGE: 안감");
	}

	public static Manuscript read(String name) throws Exception {
		JsonNode root = json("/explainer/" + name + ".manuscript.json");
		List<SlideDraft> slides = new ArrayList<>();
		for (JsonNode s : root.path("slides")) {
			List<Sentence> sentences = new ArrayList<>();
			s.path("sentences").forEach(t -> sentences.add(new Sentence(t.path("id").asString(), t.path("text").asString(),
					Sentence.Kind.valueOf(t.path("kind").asString()))));
			JsonNode d = s.path("diagram");
			List<String> columns = new ArrayList<>();
			d.path("columns").forEach(c -> columns.add(c.asString()));
			List<DiagramSpec.Row> rows = new ArrayList<>();
			d.path("rows").forEach(r -> {
				List<String> cells = new ArrayList<>();
				r.path("cells").forEach(c -> cells.add(c.asString()));
				rows.add(new DiagramSpec.Row(r.path("label").asString(), cells));
			});
			List<DiagramSpec.Step> steps = new ArrayList<>();
			d.path("steps").forEach(st -> steps.add(new DiagramSpec.Step(st.path("label").asString(), st.path("detail").asString())));
			String preset = d.path("weavePreset").isNull() ? null : d.path("weavePreset").asString(null);
			slides.add(new SlideDraft(s.path("id").asString(), s.path("position").asInt(), SlideKind.valueOf(s.path("type").asString()),
					s.path("title").asString(), sentences,
					new DiagramSpec(DiagramSpec.Kind.valueOf(d.path("kind").asString()), preset, columns, rows, steps),
					s.path("photo").isObject() ? new PhotoSpec(PhotoSpec.Purpose.valueOf(s.path("photo").path("purpose").asString()),
							s.path("photo").path("briefEn").asString()) : null,
					s.path("labelEn").asString("")));
		}
		return new Manuscript(root.path("topic").asString(), root.path("titleKo").asString(), root.path("titleEn").asString(), slides,
				root.path("genre").isMissingNode() ? null : Genre.valueOf(root.path("genre").asString()), root.path("caption").asString(""));
	}

	private static JsonNode json(String path) throws Exception {
		try (InputStream in = SampleManuscriptsTest.class.getResourceAsStream(path)) {
			return JsonMapper.builder().build().readTree(in);
		}
	}

}
