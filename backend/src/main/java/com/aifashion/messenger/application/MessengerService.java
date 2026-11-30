package com.aifashion.messenger.application;

import java.util.List;

import com.aifashion.messenger.application.port.MessengerGateway;
import com.aifashion.messenger.config.MessengerProperties;
import com.aifashion.messenger.domain.Mode;
import com.aifashion.messenger.domain.PhotoIntent;
import com.aifashion.platform.codex.CodexUsage;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
/**
 * Routes what arrives from Telegram: commands, answer buttons and photos go to the conversation they belong to
 * (lookbook, size chart, explainer). Each tick lets the running conversations move on.
 */
@Service
public class MessengerService {

	private static final Logger log = LoggerFactory.getLogger(MessengerService.class);

	private final ObjectProvider<MessengerGateway> gateway;
	private final MessengerProperties properties;
	private final CodexUsage usage;
	private final LookbookChat lookbookChat;
	private final SizeChartChat sizeChartChat;
	private final ExplainerChat explainerChat;

	public MessengerService(ObjectProvider<MessengerGateway> gateway, MessengerProperties properties, CodexUsage usage,
			LookbookChat lookbookChat, SizeChartChat sizeChartChat, ExplainerChat explainerChat) {
		this.gateway = gateway;
		this.properties = properties;
		this.usage = usage;
		this.lookbookChat = lookbookChat;
		this.sizeChartChat = sizeChartChat;
		this.explainerChat = explainerChat;
	}

	public void onIncoming(MessengerGateway.Incoming incoming) {
		MessengerGateway chat = gateway.getObject();
		long chatId = incoming.chatId();
		String text = incoming.text();
		if (!properties.allows(chatId)) {
			if (text != null && text.startsWith("/start")) {
				send(chatId, "당신의 chat id: " + chatId + " (설정에 추가하세요)");
			}
			return;
		}
		if (incoming.callbackId() != null) {
			chat.answerButton(incoming.callbackId(), null);
			if (!sizeChartChat.button(chatId, incoming.callbackData()) && !explainerChat.button(chatId, incoming.callbackData())) {
				lookbookChat.button(chatId, incoming.callbackData());
			}
			return;
		}
		if (text != null && text.startsWith("/")) {
			command(chatId, text.strip());
			return;
		}
		String fileId = incoming.photoFileId();
		if (fileId == null && incoming.documentFileId() != null && incoming.documentMime() != null
				&& incoming.documentMime().startsWith("image/")) {
			fileId = incoming.documentFileId();
		}
		if (fileId == null) {
			return;
		}
		PhotoIntent intent = PhotoIntent.of(incoming.caption());
		switch (intent.kind()) {
			case SIZE_CHART -> sizeChartChat.read(chatId, chat.download(fileId), intent);
			case EXPLAIN -> explainerChat.startWithPhoto(chatId, chat.download(fileId), intent);
			case CLOSET -> sizeChartChat.keep(chatId, chat.download(fileId), intent);
			default -> {
				if (lookbookChat.running(chatId)) {
					send(chatId, "진행 중인 룩북이 있어요 (/status, /cancel)");
					return;
				}
				lookbookChat.start(chatId, chat.download(fileId), incoming.caption());
			}
		}
	}

	private void command(long chatId, String text) {
		if (text.startsWith("/start")) {
			send(chatId, "안녕하세요. 당신의 chat id: " + chatId
					+ "\n\n/post — 주제 풀에서 하나 골라 글을 만들어 보내요\n/post 주제 — 그 주제로 만들어요"
					+ "\n/explain 주제 — 만들면서 확인할 곳을 물어봐요\n옷 사진 — 룩북을 만들어요\n/status — 진행 상황과 한도");
		}
		else if (text.equals("/status")) {
			String quota = usage.latest().map(u -> String.format("\nChatGPT 한도: 5시간 %.0f%%, 주간 %.0f%%",
					u.fiveHourPercent(), u.weeklyPercent())).orElse("");
			send(chatId, lookbookChat.status(chatId) + quota);
		}
		else if (text.equals("/mode auto") || text.equals("/mode confirm")) {
			Mode mode = text.endsWith("auto") ? Mode.AUTO : Mode.CONFIRM;
			lookbookChat.mode(chatId, mode);
			send(chatId, "기본 모드: " + mode);
		}
		else if (text.startsWith("/post") || text.startsWith("/글")) {
			// make and send a piece without asking back; the topic is optional (next one from the pool)
			explainerChat.post(chatId, text.replaceFirst("^/(post|글)", "").strip());
		}
		else if (text.startsWith("/explain")) {
			explainerChat.start(chatId, text.substring("/explain".length()).strip(), null);
		}
		else if (text.equals("/cancel")) {
			lookbookChat.cancel(chatId);
		}
	}

	public void tick() {
		lookbookChat.tick();
		try {
			explainerChat.tick();
		}
		catch (RuntimeException e) {
			// a failed report is retried on the next tick: its status is only marked as told after sending
			log.warn("Explainer progress report failed: {}", e.getClass().getSimpleName());
		}
	}

	private void send(long chatId, String message) {
		gateway.getObject().sendText(chatId, message, List.of());
	}

}
