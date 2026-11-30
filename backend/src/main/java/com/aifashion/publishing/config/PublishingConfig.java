package com.aifashion.publishing.config;

import java.net.http.HttpClient;
import java.time.Clock;

import com.aifashion.publishing.adapter.out.instagram.InstagramClient;
import com.aifashion.publishing.adapter.out.r2.R2Store;
import com.aifashion.publishing.application.InstagramTokens;
import com.aifashion.publishing.application.port.InstagramGateway;
import com.aifashion.publishing.application.port.TokenRepository;
import com.aifashion.publishing.application.port.PublicStore;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Connects the store and Instagram only when their credentials are configured. */
@Configuration
@EnableConfigurationProperties(PublishingProperties.class)
public class PublishingConfig {

	@Bean
	@ConditionalOnExpression("'${app.publishing.r2.account-id:}' != '' and '${app.publishing.r2.bucket:}' != ''"
			+ " and '${app.publishing.r2.access-key-id:}' != '' and '${app.publishing.r2.secret-access-key:}' != ''")
	PublicStore publicStore(PublishingProperties properties, Clock clock) {
		var r2 = properties.r2();
		return new R2Store("https://" + r2.accountId() + ".r2.cloudflarestorage.com", r2.bucket(), r2.accessKeyId(),
				r2.secretAccessKey(), r2.publicBaseUrl(), HttpClient.newHttpClient(), clock);
	}

	@Bean
	@ConditionalOnExpression("'${app.publishing.instagram.user-id:}' != '' and '${app.publishing.instagram.access-token:}' != ''")
	InstagramGateway instagramGateway(PublishingProperties properties, InstagramTokens tokens, JsonMapper json) {
		var instagram = properties.instagram();
		return new InstagramClient(instagram.baseUrl(), instagram.userId(), tokens::current, json, HttpClient.newHttpClient());
	}

	@Bean
	@ConditionalOnExpression("'${app.publishing.instagram.user-id:}' != '' and '${app.publishing.instagram.access-token:}' != ''")
	InstagramTokens instagramTokens(PublishingProperties properties, TokenRepository repository, Clock clock) {
		return new InstagramTokens(properties.instagram().accessToken(), repository, clock);
	}

}
