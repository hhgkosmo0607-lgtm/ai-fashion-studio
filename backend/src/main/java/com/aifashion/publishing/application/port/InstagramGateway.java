package com.aifashion.publishing.application.port;

import java.net.URI;
import java.util.List;
import java.util.Optional;

/** Instagram's content publishing API: make a container from public addresses, wait until it is ready, publish it. */
public interface InstagramGateway {

	/** One image of a carousel. */
	String carouselItem(URI image);

	String carousel(List<String> items, String caption);

	String reel(URI video, String caption);

	ContainerStatus status(String containerId);

	/** @return the media id of the new post */
	String publish(String containerId);

	Optional<String> permalink(String mediaId);

	/** Trades the current long-lived token for one that lasts another 60 days. */
	RefreshedToken refreshToken();

	record RefreshedToken(String accessToken, java.time.Duration expiresIn) {
	}

	enum ContainerStatus {
		IN_PROGRESS, FINISHED, PUBLISHED, ERROR, EXPIRED
	}

}
