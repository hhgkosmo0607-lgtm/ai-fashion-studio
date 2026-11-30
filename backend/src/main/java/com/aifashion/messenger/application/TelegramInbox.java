package com.aifashion.messenger.application;

import java.time.Duration;
import java.util.List;

import com.aifashion.messenger.application.port.BotSessionRepository;
import com.aifashion.messenger.application.port.MessengerGateway;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One round of reading Telegram: fetch what came after the saved offset, handle each update, and move the offset
 * past it even when handling failed, so one bad update cannot block the queue.
 */
@Service
public class TelegramInbox {

	private static final Logger log = LoggerFactory.getLogger(TelegramInbox.class);

	private final MessengerService service;
	private final BotSessionRepository sessions;
	private final ObjectProvider<MessengerGateway> gateway;

	public TelegramInbox(MessengerService service, BotSessionRepository sessions, ObjectProvider<MessengerGateway> gateway) {
		this.service = service;
		this.sessions = sessions;
		this.gateway = gateway;
	}

	/** Waits up to {@code wait} for new updates. A failing poll throws; a failing update is reported to its chat. */
	public void pollOnce(Duration wait) {
		for (var incoming : gateway.getObject().poll(sessions.offset(), wait)) {
			try {
				service.onIncoming(incoming);
			}
			catch (RuntimeException e) {
				log.error("Telegram update {} failed: {}", incoming.updateId(), e.getClass().getSimpleName());
				try {
					gateway.getObject().sendText(incoming.chatId(), "사진을 처리하지 못했어요", List.of());
				}
				catch (RuntimeException notificationFailure) {
					log.warn("Could not notify chat {} about failed update", incoming.chatId());
				}
			}
			sessions.offset(incoming.updateId());
		}
	}

}
