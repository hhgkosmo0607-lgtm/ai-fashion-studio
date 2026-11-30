package com.aifashion.messenger.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Keeps Telegram opt-in and restricts chats to configured owners. */
@ConfigurationProperties("app.telegram")
public record MessengerProperties(boolean enabled, String token, List<Long> allowedChatIds, String baseUrl) {
	public boolean active() {
		return enabled && token != null && !token.isBlank();
	}
	public boolean allows(long chatId) {
		return allowedChatIds != null && allowedChatIds.contains(chatId);
	}
}
