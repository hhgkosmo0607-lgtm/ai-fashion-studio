package com.aifashion.messenger.application.port;

import java.util.List;
import java.util.Optional;

import com.aifashion.messenger.domain.BotSession;
import com.aifashion.messenger.domain.Mode;

/** Stores bot conversations across polling and delivery attempts. */
public interface BotSessionRepository {
	void insert(BotSession session);
	void update(BotSession session);
	List<BotSession> active();
	Optional<BotSession> activeForChat(long chatId);
	Mode mode(long chatId);
	void mode(long chatId, Mode mode);
	long offset();
	void offset(long value);
}
