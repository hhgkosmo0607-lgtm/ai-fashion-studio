package com.aifashion.messenger.adapter.in.scheduling;

import java.time.Duration;

import com.aifashion.messenger.application.MessengerService;
import com.aifashion.messenger.application.TelegramInbox;
import com.aifashion.messenger.application.UnattendedPieces;
import com.aifashion.messenger.application.port.MessengerException;
import com.aifashion.messenger.config.MessengerProperties;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Keeps reading Telegram in the background while the bot is on, backing off when Telegram fails. */
@Component
public class TelegramPoller implements SmartLifecycle {

	private static final Logger log = LoggerFactory.getLogger(TelegramPoller.class);

	private final TelegramInbox inbox;
	private final MessengerService service;
	private final MessengerProperties properties;
	private final boolean scheduling;
	private final UnattendedPieces unattended;
	private volatile boolean running;
	private Thread thread;

	public TelegramPoller(TelegramInbox inbox, MessengerService service, MessengerProperties properties,
			@Value("${app.jobs.scheduling:true}") boolean scheduling, UnattendedPieces unattended) {
		this.unattended = unattended;
		this.inbox = inbox;
		this.service = service;
		this.properties = properties;
		this.scheduling = scheduling;
	}

	@Override
	public void start() {
		if (!properties.active() || running) {
			return;
		}
		running = true;
		thread = Thread.ofVirtual().name("telegram-poller").start(this::loop);
	}

	private void loop() {
		while (running) {
			try {
				inbox.pollOnce(Duration.ofSeconds(25));
			}
			catch (MessengerException e) {
				log.warn("Telegram polling failed: {}", e.getClass().getSimpleName());
				pause(e.retryAfter() == null ? Duration.ofSeconds(5) : e.retryAfter());
			}
			catch (RuntimeException e) {
				log.warn("Telegram polling failed: {}", e.getClass().getSimpleName());
				pause(Duration.ofSeconds(5));
			}
		}
	}

	private void pause(Duration duration) {
		try {
			Thread.sleep(duration);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			running = false;
		}
	}

	@Scheduled(fixedDelay = 10_000)
	void tick() {
		if (scheduling && properties.active()) {
			service.tick();
		}
		if (scheduling) {
			// pieces started in the web app have no chat; they are settled whether or not the bot is on
			unattended.tick();
		}
	}

	@Override
	public void stop() {
		running = false;
		if (thread != null) {
			thread.interrupt();
		}
	}
	@Override
	public boolean isRunning() {
		return running;
	}
}
