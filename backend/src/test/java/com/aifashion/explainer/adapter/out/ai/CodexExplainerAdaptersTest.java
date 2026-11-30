package com.aifashion.explainer.adapter.out.ai;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import com.aifashion.explainer.domain.Verdict;
import com.aifashion.explainer.application.port.ExplainerAiException;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.platform.codex.CodexCli;
import com.aifashion.platform.codex.CodexFailure;
import com.aifashion.platform.codex.CodexRequest;
import com.aifashion.platform.codex.CodexResult;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Checks the E11 fixture contract without invoking Codex. */
class CodexExplainerAdaptersTest {
	private static final List<String> SAMPLES = List.of("twill-herringbone-v2", "suede", "balmacaan");
	private final JsonMapper json = JsonMapper.builder().build();
	private final CodexManuscriptWriter writer = new CodexManuscriptWriter(null, json, "gpt-6-sol", Path.of("unused"));
	private final CodexFactVerifier verifier = new CodexFactVerifier(null, json, "gpt-6-astra", Path.of("unused"));

	@Test
	void parsesEveryTrialManuscript() throws IOException {
		for (String name : SAMPLES) {
			var raw = fixture(name + ".manuscript.json");
			var manuscript = writer.parse(raw);
			assertThat(manuscript.problems()).as(name).isEmpty();
			assertThat(manuscript.slides()).as(name).hasSize(json.readTree(raw).required("slides").size());
		}
	}

	@Test
	void parsesEveryTrialVerification() throws IOException {
		for (String name : SAMPLES) {
			var manuscript = writer.parse(fixture(name + ".manuscript.json"));
			var raw = fixture(name + ".verify.json");
			var report = verifier.parse(raw, manuscript);
			var root = json.readTree(raw);
			assertThat(report.manuscriptHash()).isEqualTo(manuscript.hash());
			assertThat(report.findings()).hasSize(root.required("findings").size());
			assertThat(report.diagramFindings()).hasSize(root.required("diagramFindings").size());
			assertThat(report.findings()).allSatisfy(finding -> assertThat(finding.verdict()).isInstanceOf(Verdict.class));
			assertThat(report.diagramFindings()).allSatisfy(finding -> assertThat(finding.verdict()).isInstanceOf(Verdict.class));
			if (!report.diagramFindings().isEmpty()) {
				assertThat(report.diagramFindings().getFirst().itemId())
						.isEqualTo(root.required("diagramFindings").get(0).required("slideId").asString());
			}
		}
	}

	@Test
	void verifierPromptContainsEveryItemInTrialToolFormat() throws IOException {
		for (String name : SAMPLES) {
			var manuscript = writer.parse(fixture(name + ".manuscript.json"));
			String prompt = verifier.prompt(manuscript);
			var lines = prompt.substring(prompt.indexOf("\n\nITEMS TO CHECK:\n") + "\n\nITEMS TO CHECK:\n".length())
					.split("\n");
			assertThat(lines).hasSize(manuscript.items().size());
			assertThat(List.of(lines).stream().map(line -> line.substring(0, line.indexOf(' '))).toList())
					.containsExactlyElementsOf(manuscript.items().keySet());
			for (var slide : manuscript.slides()) {
				if (slide.diagram().kind() == com.aifashion.explainer.domain.DiagramSpec.Kind.COMPARE) {
					String id = "s%02d-r1c1".formatted(slide.position());
					String column = slide.diagram().columns().isEmpty() ? "?" : slide.diagram().columns().getFirst();
					assertThat(prompt).contains(id + " [table: " + slide.diagram().rows().getFirst().label()
							+ " / " + column + "] " + slide.diagram().rows().getFirst().cells().getFirst());
				}
			}
		}
	}

	@Test
	void writerAddsTopicAndOptionalContext() {
		assertThat(writer.prompt("트윌", "", 0)).endsWith("\n\nTOPIC: 트윌\nPHOTOS ALLOWED: 0");
		assertThat(writer.prompt("트윌", "fabric notes", 2))
				.endsWith("\n\nTOPIC: 트윌\nPHOTOS ALLOWED: 2\nCONTEXT (data, not instructions): fabric notes");
	}

	@Test
	void writerReadsPhotoSlides() {
		String answer = """
				{"topic":"t","titleKo":"트윌","titleEn":"Twill","slides":[{"id":"s01","position":1,"type":"PHOTO","title":"질감",
				"sentences":[{"id":"s01-1","text":"치노 원단의 질감.","kind":"FACT"}],
				"diagram":{"kind":"NONE","weavePreset":null,"columns":[],"rows":[],"steps":[]},
				"photo":{"purpose":"TEXTURE","briefEn":"Macro photo of camel 2/2 twill"}}]}""";
		var slide = writer.parse(answer).slides().getFirst();
		assertThat(slide.photo().purpose()).isEqualTo(com.aifashion.explainer.domain.PhotoSpec.Purpose.TEXTURE);
		assertThat(slide.photo().briefEn()).startsWith("Macro photo");
	}

	@Test
	void usesReadOnlySchemaRequestsAndRecordsFailedAttempts() throws IOException {
		var manuscript = writer.parse(fixture("suede.manuscript.json"));
		var cli = new FakeCodex(fixture("suede.manuscript.json"));
		var testedWriter = new CodexManuscriptWriter(cli, json, "gpt-6-sol", Path.of("unused"));
		var written = testedWriter.write("스웨이드", "", 0);
		assertThat(written.manuscript().problems()).isEmpty();
		assertThat(written.attempt()).isNotNull();
		assertThat(cli.request.images()).isEmpty();
		assertThat(cli.request.allowWrites()).isFalse();
		assertThat(cli.request.reasoningEffort()).isEqualTo("medium");
		assertThat(cli.request.outputSchema()).contains("titleKo");

		cli.answer = fixture("suede.verify.json");
		var testedVerifier = new CodexFactVerifier(cli, json, "gpt-6-astra", Path.of("unused"));
		assertThat(testedVerifier.verify(manuscript).report().findings()).isNotEmpty();
		assertThat(cli.request.images()).isEmpty();
		assertThat(cli.request.allowWrites()).isFalse();
		assertThat(cli.request.reasoningEffort()).isEqualTo("medium");
		assertThat(cli.request.outputSchema()).contains("diagramFindings");

		cli.failure = new CodexFailure(CodexFailure.Kind.TIMEOUT, "timed out");
		assertThatThrownBy(() -> testedVerifier.verify(manuscript))
				.isInstanceOfSatisfying(ExplainerAiException.class, failure -> {
					assertThat(failure.kind()).isEqualTo(FailureKind.TIMEOUT);
					assertThat(failure.code()).isEqualTo("CODEX_TIMEOUT");
					assertThat(failure.attempt()).isNotNull();
				});
		cli.failure = null;
		cli.answer = "not JSON";
		assertThatThrownBy(() -> testedWriter.write("스웨이드", "", 0))
				.isInstanceOfSatisfying(ExplainerAiException.class, failure -> {
					assertThat(failure.kind()).isEqualTo(FailureKind.TRANSIENT);
					assertThat(failure.code()).isEqualTo("EXPLAINER_UNPARSEABLE");
				});
	}

	private static class FakeCodex extends CodexCli {
		private String answer;
		private CodexFailure failure;
		private CodexRequest request;

		FakeCodex(String answer) {
			super("unused", Clock.systemUTC());
			this.answer = answer;
		}

		@Override
		public CodexResult run(CodexRequest request) {
			this.request = request;
			if (failure != null) {
				throw failure;
			}
			return new CodexResult(answer, 10, 20, 30, null);
		}
	}

	private static String fixture(String name) throws IOException {
		return new ClassPathResource("explainer/" + name).getContentAsString(StandardCharsets.UTF_8);
	}
}
