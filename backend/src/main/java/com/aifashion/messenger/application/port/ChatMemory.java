package com.aifashion.messenger.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What the bot remembers per chat outside lookbook sessions (V10). */
public interface ChatMemory {

	/** The garment this chat sent last; a size chart caption attaches to it. */
	Optional<UUID> lastGarment(long chatId);

	void rememberGarment(long chatId, UUID garmentId);

	/** Who to tell when this size chart has been read. */
	void rememberSizeChart(UUID sizeChartId, long chatId);

	Optional<Long> chatOfSizeChart(UUID sizeChartId);

	/** An explainer this chat started (F11); the bot reports its progress there. */
	void rememberExplainer(UUID explainerId, long chatId);

	Optional<Long> chatOfExplainer(UUID explainerId);

	/** Requests not finished yet (finished = DELIVERED or FAILED). Besides explainer statuses, EXPORTING marks a carousel being made. */
	List<ExplainerRequest> openExplainers();

	void explainerTold(UUID explainerId, String status);

	record ExplainerRequest(UUID explainerId, long chatId, String lastStatus) {
	}

}
