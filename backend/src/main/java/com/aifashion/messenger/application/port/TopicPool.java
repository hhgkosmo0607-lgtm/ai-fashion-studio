package com.aifashion.messenger.application.port;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Topics waiting to be made into a piece (three lanes that take turns) and the pieces that were made automatically,
 * i.e. reviewed by rule instead of asking in the chat (V22, V23).
 */
public interface TopicPool {

	enum Lane { OUTFIT, HISTORY, CURIOSITY }

	record Topic(UUID id, Lane lane, String topic, LocalDate usedOn, UUID explainerId) {
	}

	/** @param lane null when the topic was given with the request instead of taken from the pool */
	record Piece(UUID explainerId, Lane lane, Instant createdAt) {
	}

	List<Topic> topics();

	Topic add(Lane lane, String topic);

	/** Removes a topic that has not been used yet. */
	void remove(UUID topicId);

	/** The oldest unused topic of the lane. */
	Optional<Topic> next(Lane lane);

	void markUsed(UUID topicId, LocalDate date, UUID explainerId);

	void remember(UUID explainerId, Lane lane);

	/** Newest first. */
	List<Piece> recent(int limit);

	/** True for a piece made automatically: it is reviewed by rule instead of asking in the chat. */
	boolean automatic(UUID explainerId);
}
