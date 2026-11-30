package com.aifashion.export.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.aifashion.explainer.api.ManuscriptView;
import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.export.application.ExplainerSlideComposition;
import com.aifashion.platform.DomainException;
import org.junit.jupiter.api.Test;
import com.aifashion.explainer.domain.SampleManuscriptsTest;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExplainerSlideComposerTest {
	@ParameterizedTest
	@ValueSource(strings = {"twill-herringbone-v2", "suede", "balmacaan"})
	void composesApprovedManuscriptShape(String name) throws Exception {
		var sample = SampleManuscriptsTest.read(name);
		var view = view(name);
		List<Slide> slides = new ExplainerSlideComposer().compose(UUID.randomUUID(), ExplainerSlideComposition.source(view, List.of()), UUID::randomUUID, Instant.EPOCH);
		var carousel = slides.stream().filter(s -> s.format() == SlideFormat.CAROUSEL_4x5).toList();
		// every manuscript page plus the closing logo page
		assertThat(carousel).hasSize(sample.slides().size() + 1);
		assertThat(carousel.getLast().type()).isEqualTo(SlideType.EX_CLOSING);
		assertThat(carousel).allSatisfy(s -> assertThat(s.content()).containsKey("layout"));
		// no separate reel pages: the reel plays the carousel
		assertThat(slides).hasSameSizeAs(carousel);
	}

	@Test void photoUsesAcceptedImageAndRejectsMissingPhoto() throws Exception {
		var source = view("suede");
		var target = source.slides().get(1);
		var photo = new ManuscriptView.Slide(target.id(), target.position(), "PHOTO", target.title(),
				target.sentences(), target.diagram(), new ManuscriptView.Photo("TEXTURE", "Suede texture"));
		var slides = new java.util.ArrayList<>(source.slides());
		slides.set(1, photo);
		var manuscript = new ManuscriptView(source.topic(), source.titleKo(), source.titleEn(), slides);
		UUID imageId = UUID.randomUUID();
		var image = new ExplainerView.ImageView(photo.id(), imageId, "ACCEPTED", 1, null);
		var result = new ExplainerSlideComposer().compose(UUID.randomUUID(), ExplainerSlideComposition.source(manuscript, List.of(image)),
				UUID::randomUUID, Instant.EPOCH);
		assertThat(result.stream().filter(s -> s.type() == SlideType.EX_PHOTO))
				.allSatisfy(s -> assertThat(s.content()).containsEntry("photoId", imageId.toString()));
		assertThatThrownBy(() -> new ExplainerSlideComposer().compose(UUID.randomUUID(), ExplainerSlideComposition.source(manuscript, List.of()),
				UUID::randomUUID, Instant.EPOCH)).isInstanceOf(DomainException.class)
				.hasMessageContaining("accepted photo missing");
	}

	static ManuscriptView view(String name) throws Exception {
		var sample = SampleManuscriptsTest.read(name);
		return new ManuscriptView(sample.topic(), sample.titleKo(), sample.titleEn(), sample.slides().stream()
				.map(s -> new ManuscriptView.Slide(s.id(), s.position(), s.kind().name(), s.title(),
						s.sentences().stream().map(t -> new ManuscriptView.Sentence(t.id(), t.text(), t.kind().name())).toList(),
						new ManuscriptView.Diagram(s.diagram().kind().name(), s.diagram().weavePreset(),
								s.diagram().columns(), s.diagram().rows().stream()
									.map(r -> new ManuscriptView.Row(r.label(), r.cells())).toList(),
								s.diagram().steps().stream().map(st -> new ManuscriptView.Step(st.label(), st.detail())).toList()),
						s.photo() == null ? null : new ManuscriptView.Photo(s.photo().purpose().name(), s.photo().briefEn()), s.labelEn()))
				.toList(), sample.genre().name(), sample.caption());
	}
}
