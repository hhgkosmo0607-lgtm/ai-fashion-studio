package com.aifashion.messenger.adapter.in.web;

import java.util.List;
import java.util.UUID;

import com.aifashion.messenger.application.AutoMaker;
import com.aifashion.messenger.application.TopicSuggestions;
import com.aifashion.platform.DomainException;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Automatic pieces in the web app: the topic pool, the pieces made so far, and "make one now". */
@RestController
@RequestMapping("/api/v1/auto")
class AutoController {

	private final AutoMaker auto;
	private final TopicSuggestions suggestions;

	AutoController(AutoMaker auto, TopicSuggestions suggestions) {
		this.suggestions = suggestions;
		this.auto = auto;
	}

	record TopicView(UUID id, String lane, String topic, String usedOn, UUID explainerId) {
	}

	record PieceView(UUID explainerId, String lane, String createdAt) {
	}

	/**
	 * @param suggesting the AI is thinking of new topics; they appear in {@code topics} when it is done
	 * @param suggestFailure why the last request for suggestions failed, or null
	 */
	record AutoView(List<TopicView> topics, List<PieceView> pieces, boolean suggesting, String suggestFailure) {
	}

	record AddTopic(String lane, String topic) {
	}

	record StartRequest(String topic) {
	}

	@GetMapping
	AutoView view() {
		return new AutoView(
				auto.topics().stream().map(t -> new TopicView(t.id(), t.lane().name(), t.topic(),
						t.usedOn() == null ? null : t.usedOn().toString(), t.explainerId())).toList(),
				auto.pieces(10).stream().map(p -> new PieceView(p.explainerId(), p.lane() == null ? null : p.lane().name(),
						p.createdAt().toString())).toList(),
				suggestions.state().running(), suggestions.state().failure());
	}

	@PostMapping("/topics")
	AutoView add(@RequestBody AddTopic request) {
		auto.addTopic(request.lane(), request.topic());
		return view();
	}

	/** Asks the AI for a few new topics per lane (one call on the ChatGPT plan); they are added to the pool. */
	@PostMapping("/topics/suggest")
	AutoView suggest() {
		suggestions.request();
		return view();
	}

	@DeleteMapping("/topics/{id}")
	AutoView remove(@PathVariable UUID id) {
		auto.removeTopic(id);
		return view();
	}

	/** Makes a piece now: the given topic, or the next one from the pool. The result is seen in the web app. */
	@PostMapping("/start")
	AutoView start(@RequestBody(required = false) StartRequest request) {
		if (auto.start(request == null ? null : request.topic(), null).isEmpty()) {
			throw new DomainException("AUTO_NO_TOPIC", "the topic pool is empty");
		}
		return view();
	}
}
