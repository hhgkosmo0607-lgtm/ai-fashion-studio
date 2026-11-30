package com.aifashion.explainer.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Supplies the whole review screen from one consistent aggregate version. */
public record ExplainerView(UUID id, String status, String topic, UUID garmentId, ManuscriptView manuscript,
		Map<String, FindingView> findings, Map<String, DecisionView> decisions, List<String> pending,
		boolean stale, String failure, int version, Instant updatedAt, int photos, List<ImageView> images) {

	public ExplainerView(UUID id, String status, String topic, UUID garmentId, ManuscriptView manuscript,
			Map<String, FindingView> findings, Map<String, DecisionView> decisions, List<String> pending, boolean stale,
			String failure, int version, Instant updatedAt, int photos) {
		this(id, status, topic, garmentId, manuscript, findings, decisions, pending, stale, failure, version, updatedAt,
				photos, List.of());
	}

	/** A piece without photos. */
	public ExplainerView(UUID id, String status, String topic, UUID garmentId, ManuscriptView manuscript,
			Map<String, FindingView> findings, Map<String, DecisionView> decisions, List<String> pending, boolean stale,
			String failure, int version, Instant updatedAt) {
		this(id, status, topic, garmentId, manuscript, findings, decisions, pending, stale, failure, version, updatedAt, 0);
	}

	/** Displays the verifier's reason beside the affected item. */
	public record FindingView(String verdict, String reason, String suggestedCorrection) { }
	/** Displays the user's choice alongside the text version it covers. */
	public record DecisionView(String textHash, String choice) { }
	/** A checkable item as a person reads it; only whole sentences can be deleted. */
	public record ItemView(String id, String text, boolean deletable) { }

	/**
	 * @param quality the automatic look at the photo: PASS, FAIL, UNCHECKED, or null when it was not looked at
	 * @param qualityNote what is wrong, for FAIL
	 */
	public record ImageView(String slideId, UUID imageId, String status, int attempt, String failure, String quality,
			String qualityNote) {

		public ImageView(String slideId, UUID imageId, String status, int attempt, String failure) {
			this(slideId, imageId, status, attempt, failure, null, null);
		}
	}
}
