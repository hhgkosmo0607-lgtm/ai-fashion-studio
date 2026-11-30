package com.aifashion.publishing.api;

import java.util.List;
import java.util.UUID;

/** What other modules (the web app, the messenger bot) may ask publishing to do. */
public interface Publishing {

	/** False until both the public store and the Instagram account are configured. */
	boolean available();

	/**
	 * Posts the newest finished export of that kind. Asking again while a post is under way or already published
	 * returns that post: a piece is never posted twice.
	 *
	 * @param kind CAROUSEL or REEL
	 */
	PostView request(UUID explainerId, String kind);

	/** Newest first. */
	List<PostView> posts(UUID explainerId);

	/** Finished posts (published or failed) nobody has been told about yet. */
	List<PostView> unannounced();

	void announced(UUID postId);

}
