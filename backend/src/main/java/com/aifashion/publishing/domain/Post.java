package com.aifashion.publishing.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One request to put a piece on Instagram. A piece has at most one live (pending or published) post per kind, so it
 * cannot be posted twice; after a failure a new post may be requested.
 *
 * @param exportId the rendered files this post uses
 * @param containerId Instagram's container, kept before publishing so an interrupted run can ask what became of it
 */
public record Post(UUID id, UUID explainerId, Kind kind, Status status, UUID exportId, String containerId,
		String mediaId, String permalink, String failure, Instant createdAt, Instant updatedAt) {

	/** Instagram takes at most 20 items in one carousel (and needs two to call it one). */
	public static final int MAX_CAROUSEL_ITEMS = 20;
	public static final int MAX_CAPTION = 2200;

	public enum Kind {
		CAROUSEL, REEL
	}

	public enum Status {
		PENDING, PUBLISHED, FAILED
	}

	public Post {
		Objects.requireNonNull(id);
		Objects.requireNonNull(explainerId);
		Objects.requireNonNull(kind);
		Objects.requireNonNull(status);
		Objects.requireNonNull(exportId);
	}

	public static Post request(UUID id, UUID explainerId, Kind kind, UUID exportId, Instant now) {
		return new Post(id, explainerId, kind, Status.PENDING, exportId, null, null, null, null, now, now);
	}

	public boolean live() {
		return status != Status.FAILED;
	}

	public Post withContainer(String container, Instant now) {
		return new Post(id, explainerId, kind, status, exportId, container, mediaId, permalink, failure, createdAt, now);
	}

	public Post published(String mediaId, String permalink, Instant now) {
		return new Post(id, explainerId, kind, Status.PUBLISHED, exportId, containerId, mediaId, permalink, null, createdAt, now);
	}

	public Post failed(String reason, Instant now) {
		return new Post(id, explainerId, kind, Status.FAILED, exportId, containerId, null, null, reason, createdAt, now);
	}

	/** Why these files cannot be one post, or null. */
	public static String problem(Kind kind, int images, int videos, String caption) {
		if (caption != null && caption.length() > MAX_CAPTION) {
			return "the caption is longer than " + MAX_CAPTION + " characters";
		}
		if (kind == Kind.REEL) {
			return videos == 1 ? null : "a reel needs exactly one video";
		}
		if (images < 2 || images > MAX_CAROUSEL_ITEMS) {
			return "a carousel has 2 to " + MAX_CAROUSEL_ITEMS + " images, not " + images;
		}
		return null;
	}

}
