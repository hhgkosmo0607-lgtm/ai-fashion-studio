package com.aifashion.explainer.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.io.InputStream;

/** Exposes editorial review without allowing callers to mutate the aggregate directly. */
public interface Explainers {
	ExplainerView create(String topic, UUID garmentId);

	/** @param photos PHOTO slides (generated fabric images) the piece may use, 0..2 */
	ExplainerView create(String topic, UUID garmentId, int photos);
	Optional<ExplainerView> find(UUID id);

	/** The manuscript's checkable items in reading order (empty before writing). */
	List<ExplainerView.ItemView> items(UUID id);
	List<ExplainerView> recent(int limit);
	ExplainerView edit(UUID id, ManuscriptView manuscript);
	ExplainerView decide(UUID id, String itemId, String choice);
	ExplainerView approve(UUID id, boolean confirmWrong);
	ExplainerView requestWriting(UUID id);
	ExplainerView requestVerification(UUID id);
	ExplainerView acceptImage(UUID explainerId, UUID imageId);
	ExplainerView regenerateImage(UUID explainerId, String slideId);
	ExplainerView removePhotoSlide(UUID explainerId, String slideId);
	Optional<InputStream> imageContent(UUID imageId);

	/**
	 * Has the photos that are ready and not yet looked at checked for visible defects, in one AI call. Asking again for
	 * the same photos changes nothing. The verdicts arrive on {@link ExplainerView.ImageView#quality()}.
	 */
	ExplainerView requestPhotoCheck(UUID id);

	/** The Simplified Chinese edition (made automatically on approval). */
	TranslationView translation(UUID id);

	/** Makes the Chinese edition again, e.g. after a failure or an edit. Only for an approved piece. */
	TranslationView requestTranslation(UUID id);
}
