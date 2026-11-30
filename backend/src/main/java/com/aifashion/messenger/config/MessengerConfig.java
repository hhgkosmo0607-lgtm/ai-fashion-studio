package com.aifashion.messenger.config;

import java.net.http.HttpClient;

import com.aifashion.messenger.application.port.MessengerGateway;
import com.aifashion.messenger.adapter.out.telegram.TelegramClient;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Connects the Telegram adapter only when credentials are configured. */
@Configuration
@EnableConfigurationProperties(MessengerProperties.class)
public class MessengerConfig {
	@Bean
	@ConditionalOnExpression("'${app.telegram.enabled:false}' == 'true' and '${app.telegram.token:}' != ''")
	MessengerGateway messengerGateway(MessengerProperties properties, JsonMapper json) {
		return new TelegramClient(properties.baseUrl(), properties.token(), json, HttpClient.newHttpClient());
	}
}
