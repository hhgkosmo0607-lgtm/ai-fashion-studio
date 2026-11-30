package com.aifashion.messenger.application;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.explainer.api.Explainers;
import com.aifashion.export.api.ExportCommands;
import com.aifashion.messenger.application.port.ChatMemory;
import com.aifashion.messenger.application.port.TopicPool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;

/**
 * Automatic pieces that no chat is waiting for (started with the button in the web app). The chat's own tick settles
 * the pieces a chat asked for; these would otherwise sit in REVIEW with their topic and their share of the plan
 * spent. They are settled by the same rules, and the carousel and reel are made so the result can be seen in the web
 * app. A piece the rules stop at is left for a person, once.
 */
@Service
public class UnattendedPieces {

	private static final Logger log = LoggerFactory.getLogger(UnattendedPieces.class);
	/** How far back to look; older pieces were settled or left to a person long ago. */
	private static final int RECENT = 20;

	private final AutoMaker auto;
	private final TopicPool pool;
	private final ChatMemory memory;
	private final Explainers explainers;
	private final ExportCommands exports;
	private final Set<UUID> leftToAPerson = ConcurrentHashMap.newKeySet();

	UnattendedPieces(AutoMaker auto, TopicPool pool, ChatMemory memory, Explainers explainers, ExportCommands exports) {
		this.auto = auto;
		this.pool = pool;
		this.memory = memory;
		this.explainers = explainers;
		this.exports = exports;
	}

	public void tick() {
		for (TopicPool.Piece piece : pool.recent(RECENT)) {
			UUID id = piece.explainerId();
			if (leftToAPerson.contains(id)) {
				continue;
			}
			try {
				if (memory.chatOfExplainer(id).isPresent()) {
					continue;
				}
				ExplainerView v = explainers.find(id).orElse(null);
				if (v == null || !"REVIEW".equals(v.status())) {
					continue;
				}
				AutoMaker.Review settled = auto.review(v);
				if (settled.outcome() == AutoMaker.Outcome.STOPPED) {
					leftToAPerson.add(id);
					log.info("automatic piece {} is left for a person: {}", id, settled.note());
				}
				else if (settled.outcome() == AutoMaker.Outcome.APPROVED) {
					exports.composeExplainer(id);
					exports.requestExplainerExport(id, "CAROUSEL");
					exports.requestExplainerExport(id, "REEL");
					log.info("automatic piece {} settled: {}", id, settled.note());
				}
			}
			catch (RuntimeException e) {
				// tried again on the next tick; one piece never holds up the others
				log.warn("could not settle automatic piece {}", id, e);
			}
		}
	}

}
