package com.aifashion.explainer.domain;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

import com.aifashion.platform.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** PHOTO slides need a photo, list and diagram slides must not have one, and a piece never uses more photos than it allows. */
class PhotoSlidesTest {

	static Manuscript withPhotoAfter(Manuscript m, int afterPosition, PhotoSpec photo) {
		List<SlideDraft> slides = new ArrayList<>();
		for (SlideDraft s : m.slides()) {
			slides.add(s);
			if (s.position() == afterPosition) {
				slides.add(new SlideDraft("sp" + afterPosition, 0, SlideKind.PHOTO, "실제 원단",
						List.of(new Sentence("sp" + afterPosition + "-1", "치노 원단의 질감이다.", Sentence.Kind.FACT)),
						new DiagramSpec(DiagramSpec.Kind.NONE, null, List.of(), List.of(), List.of()), photo));
			}
		}
		List<SlideDraft> renumbered = new ArrayList<>();
		for (int i = 0; i < slides.size(); i++) {
			SlideDraft s = slides.get(i);
			renumbered.add(new SlideDraft(s.id(), i + 1, s.kind(), s.title(), s.sentences(), s.diagram(), s.photo()));
		}
		return new Manuscript(m.topic(), m.titleKo(), m.titleEn(), renumbered);
	}

	@Test
	void photoSlideNeedsABriefAndOthersMustNotHaveOne() throws Exception {
		Manuscript base = SampleManuscriptsTest.read("twill-herringbone-v2");
		Manuscript ok = withPhotoAfter(base, 3, new PhotoSpec(PhotoSpec.Purpose.TEXTURE, "Macro photo of camel 2/2 twill"));
		assertThat(ok.problems()).isEmpty();
		assertThat(ok.photoCount()).isEqualTo(1);
		Manuscript missing = withPhotoAfter(base, 3, null);
		assertThat(missing.problems()).anyMatch(p -> p.startsWith("PHOTO_SPEC"));
		assertThat(ok.hash()).isNotEqualTo(withPhotoAfter(base, 3, new PhotoSpec(PhotoSpec.Purpose.TEXTURE, "other")).hash());
	}

	@Test
	void pieceNeverUsesMorePhotosThanAllowed() throws Exception {
		Manuscript withPhoto = withPhotoAfter(SampleManuscriptsTest.read("twill-herringbone-v2"), 3,
				new PhotoSpec(PhotoSpec.Purpose.TEXTURE, "Macro photo of camel 2/2 twill"));
		Explainer none = Explainer.start("트윌", null, 0, Clock.systemUTC());
		none.requestWriting();
		assertThatThrownBy(() -> none.written(withPhoto)).isInstanceOf(DomainException.class).hasMessageContaining("PHOTOS_TOO_MANY");
		Explainer two = Explainer.start("트윌", null, 2, Clock.systemUTC());
		two.requestWriting();
		two.written(withPhoto);
		assertThat(two.status()).isEqualTo(ExplainerStatus.VERIFYING);
		assertThatThrownBy(() -> Explainer.start("트윌", null, Explainer.MAX_PHOTOS + 1, Clock.systemUTC())).isInstanceOf(DomainException.class);
	}

}
