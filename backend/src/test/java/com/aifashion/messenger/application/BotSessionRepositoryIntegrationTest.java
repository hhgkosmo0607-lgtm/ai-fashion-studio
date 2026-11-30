package com.aifashion.messenger.application;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.messenger.domain.Mode;
import com.aifashion.messenger.application.port.BotSessionRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "app.scheduling.enabled=false")
@Import(TestcontainersConfiguration.class)
class BotSessionRepositoryIntegrationTest {

	@Autowired BotSessionRepository sessions;

	@Test
	void modeAndOffsetRoundTrip() {
		long chat = System.nanoTime();
		assertThat(sessions.mode(chat)).isEqualTo(Mode.AUTO);
		sessions.mode(chat, Mode.CONFIRM);
		assertThat(sessions.mode(chat)).isEqualTo(Mode.CONFIRM);
		sessions.offset(123);
		assertThat(sessions.offset()).isEqualTo(123);
	}
}
