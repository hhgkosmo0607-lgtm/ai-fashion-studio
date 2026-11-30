package com.aifashion.messenger.application;

import java.time.Duration;
import java.util.List;

import com.aifashion.messenger.application.port.BotSessionRepository;
import com.aifashion.messenger.application.port.MessengerGateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Checks that a bad update cannot hold the Telegram offset indefinitely. */
class TelegramInboxTest {

	@Test
	void advancesOffsetAfterIncomingFailure() {
		MessengerService service = mock(MessengerService.class);
		BotSessionRepository sessions = mock(BotSessionRepository.class);
		MessengerGateway gateway = mock(MessengerGateway.class);
		@SuppressWarnings("unchecked")
		ObjectProvider<MessengerGateway> provider = mock(ObjectProvider.class);
		when(provider.getObject()).thenReturn(gateway);
		var incoming = new MessengerGateway.Incoming(7, 1, null, null, "image", null, null, null, null);
		when(gateway.poll(anyLong(), any(Duration.class))).thenReturn(List.of(incoming));
		doThrow(new IllegalStateException("bad image")).when(service).onIncoming(incoming);

		new TelegramInbox(service, sessions, provider).pollOnce(Duration.ofSeconds(1));

		verify(sessions).offset(7);
		verify(gateway).sendText(1, "사진을 처리하지 못했어요", List.of());
	}

}
