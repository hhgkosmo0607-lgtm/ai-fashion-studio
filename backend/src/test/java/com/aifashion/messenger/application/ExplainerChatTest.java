package com.aifashion.messenger.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.explainer.api.Explainers;
import com.aifashion.explainer.api.ManuscriptView;
import com.aifashion.messenger.application.port.MessengerGateway;
import com.aifashion.wardrobe.api.Wardrobe;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** F11 over Telegram: start, progress reports once per status, flagged items as buttons, only the asking chat may act. */
class ExplainerChatTest {

	final Explainers explainers = mock(Explainers.class);
	final AutoMaker auto = mock(AutoMaker.class);
	final MessengerServiceTest.MemoryChats memory = new MessengerServiceTest.MemoryChats();
	final MessengerGateway gateway = mock(MessengerGateway.class);
	final com.aifashion.export.api.ExportCommands exports = mock(com.aifashion.export.api.ExportCommands.class);
	final com.aifashion.platform.storage.WorkArea workArea = mock(com.aifashion.platform.storage.WorkArea.class);
	final com.aifashion.publishing.api.Publishing publishing = mock(com.aifashion.publishing.api.Publishing.class);
	final ExplainerChat chat;
	final UUID id = UUID.randomUUID();

	@SuppressWarnings("unchecked")
	ExplainerChatTest() {
		ObjectProvider<MessengerGateway> provider = mock(ObjectProvider.class);
		when(provider.getIfAvailable()).thenReturn(gateway);
		chat = new ExplainerChat(explainers, memory, mock(Wardrobe.class), exports, workArea, provider, auto, publishing,
				java.time.Clock.fixed(Instant.parse("2026-11-27T00:00:00Z"), java.time.ZoneOffset.UTC));
	}

	static ManuscriptView manuscript() {
		var empty = new ManuscriptView.Diagram("NONE", null, List.of(), List.of(), List.of());
		var table = new ManuscriptView.Diagram("COMPARE", null, List.of("스웨이드", "누벅"),
				List.of(new ManuscriptView.Row("면", List.of("안쪽", "바깥"))), List.of());
		return new ManuscriptView("스웨이드", "스웨이드", "Suede", List.of(
				new ManuscriptView.Slide("s01", 1, "COVER", "스웨이드", List.of(), empty),
				new ManuscriptView.Slide("s02", 2, "DEFINITION", "가죽이다",
						List.of(new ManuscriptView.Sentence("s02-1", "스웨이드는 잔털을 낸 가죽이다.", "FACT")), empty),
				new ManuscriptView.Slide("s03", 3, "COMPARISON", "누벅과 비교", List.of(), table)));
	}

	ExplainerView view(String status, List<String> pending) {
		return new ExplainerView(id, status, "스웨이드", null, manuscript(),
				Map.of("s02-1", new ExplainerView.FindingView("CHECK", "조건이 필요해요", null)), Map.of(), pending, false, null, 0,
				Instant.EPOCH);
	}

	@Test
	void startWritesAndRemembersTheChat() {
		when(explainers.create("트윌", null)).thenReturn(view("DRAFT", List.of()));
		chat.start(7, "트윌", null);
		verify(explainers).requestWriting(id);
		assertThat(memory.chatOfExplainer(id)).contains(7L);
	}

	@Test
	void reviewIsReportedOnceWithButtonsPerFlaggedItem() {
		memory.rememberExplainer(id, 7);
		when(explainers.find(id)).thenReturn(Optional.of(view("REVIEW", List.of("s02-1", "s03-r1c1"))));
		when(explainers.items(id)).thenReturn(List.of(
				new ExplainerView.ItemView("s02-1", "스웨이드는 잔털을 낸 가죽이다.", true),
				new ExplainerView.ItemView("s03-r1c1", "면 / 스웨이드: 안쪽", false)));
		chat.tick();
		chat.tick();
		var text = ArgumentCaptor.forClass(String.class);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<List<MessengerGateway.Button>>> buttons = ArgumentCaptor.forClass(List.class);
		verify(gateway, times(1)).sendText(eq(7L), text.capture(), buttons.capture());
		assertThat(text.getValue()).contains("확인할 항목 2개").contains("[확인 필요] 스웨이드는 잔털을 낸 가죽이다.")
			.contains("→ 조건이 필요해요").contains("면 / 스웨이드: 안쪽");
		// a sentence can be deleted, a table cell only confirmed
		assertThat(buttons.getValue().get(0)).extracting(MessengerGateway.Button::data)
			.containsExactly("ex:" + id + ":s02-1:K", "ex:" + id + ":s02-1:D");
		assertThat(buttons.getValue().get(1)).extracting(MessengerGateway.Button::data).containsExactly("ex:" + id + ":s03-r1c1:K");
	}

	@Test
	void buttonsDecideForTheAskingChatOnly() {
		memory.rememberExplainer(id, 7);
		when(explainers.decide(id, "s02-1", "DELETE")).thenReturn(view("REVIEW", List.of()));
		assertThat(chat.button(8, "ex:" + id + ":s02-1:D")).isTrue();
		verify(explainers, never()).decide(any(), anyString(), anyString());
		chat.button(7, "ex:" + id + ":s02-1:D");
		verify(explainers).decide(id, "s02-1", "DELETE");
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<List<MessengerGateway.Button>>> buttons = ArgumentCaptor.forClass(List.class);
		verify(gateway).sendText(anyLong(), anyString(), buttons.capture());
		assertThat(buttons.getValue().getFirst().getFirst().data()).isEqualTo("exok:" + id);
		chat.button(7, "exok:" + id);
		// the chat has no photo picker: finishing uses the photos that are there, then approves
		verify(auto).finish(id);
		verify(exports).composeExplainer(id);
		verify(exports).requestExplainerExport(id, "CAROUSEL");
		verify(exports).requestExplainerExport(id, "REEL");
		assertThat(memory.told.get(id)).isEqualTo("EXPORTING");
	}

	/** Korean carousel with its caption, then the reel, then the Chinese carousel with its caption: each part once. */
	@Test
	void finishedPieceIsDeliveredInThreeParts(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) throws Exception {
		memory.rememberExplainer(id, 7);
		memory.explainerTold(id, "EXPORTING");
		when(explainers.find(id)).thenReturn(Optional.of(view("APPROVED", List.of())));
		UUID carouselId = UUID.randomUUID();
		UUID reelId = UUID.randomUUID();
		UUID chineseId = UUID.randomUUID();
		var carousel = new com.aifashion.export.api.ExportView(carouselId, "CAROUSEL", "READY", null,
				List.of(Map.of("name", "02-ex-definition.jpg"), Map.of("name", "01-ex-cover.jpg"), Map.of("name", "caption.txt"),
						Map.of("name", "carousel.zip")), Map.of(), null, Instant.EPOCH);
		var reel = new com.aifashion.export.api.ExportView(reelId, "REEL", "READY", null, List.of(Map.of("name", "reel.mp4")),
				Map.of(), null, Instant.EPOCH);
		var chinese = new com.aifashion.export.api.ExportView(chineseId, "CAROUSEL_ZH", "READY", null,
				List.of(Map.of("name", "01-ex-cover.jpg"), Map.of("name", "caption.txt")), Map.of(), null, Instant.EPOCH);
		List<com.aifashion.export.api.ExportView> made = new java.util.ArrayList<>(List.of(carousel, reel));
		when(exports.explainerExports(id)).thenAnswer(inv -> List.copyOf(made));
		when(exports.requestExplainerExport(id, "CAROUSEL_ZH")).thenAnswer(inv -> {
			made.add(chinese);
			return chinese;
		});
		when(exports.file(any(), anyString())).thenAnswer(inv -> Optional.of(new java.io.ByteArrayInputStream(
				(inv.getArgument(0).equals(chineseId) ? "中文说明 #穿搭" : "캡션 #아메카지").getBytes(java.nio.charset.StandardCharsets.UTF_8))));
		when(explainers.translation(id)).thenReturn(new com.aifashion.explainer.api.TranslationView("READY", manuscript(), null));
		when(workArea.folder(anyString(), eq(id), eq(1))).thenReturn(tmp);
		when(workArea.save(any(), any())).thenAnswer(inv -> inv.getArgument(1));

		// one message per tick: album, original files, caption
		chat.tick();
		assertThat(memory.told.get(id)).isEqualTo("SENT_KO_ALBUM");
		chat.tick();
		chat.tick();
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<java.nio.file.Path>> photos = ArgumentCaptor.forClass(List.class);
		verify(gateway, times(1)).sendPhotos(eq(7L), photos.capture(), anyString());
		assertThat(photos.getValue()).extracting(p -> p.getFileName().toString()).containsExactly("01-ex-cover.jpg", "02-ex-definition.jpg");
		verify(gateway).sendText(eq(7L), eq("캡션 #아메카지"), any());
		assertThat(memory.told.get(id)).isEqualTo("SENT_KO");

		chat.tick();
		chat.tick();
		verify(gateway, times(1)).sendVideo(eq(7L), any(), anyString());
		assertThat(memory.told.get(id)).isEqualTo("SENT_REEL");

		chat.tick(); // asks for the Chinese carousel
		verify(exports).requestExplainerExport(id, "CAROUSEL_ZH");
		chat.tick();
		chat.tick();
		chat.tick();
		verify(gateway, times(2)).sendPhotos(eq(7L), any(), anyString());
		verify(gateway, times(2)).sendDocuments(eq(7L), any(), anyString());
		verify(gateway).sendText(eq(7L), eq("中文说明 #穿搭"), any());
		assertThat(memory.told.get(id)).isEqualTo("DELIVERED");

		chat.tick();
		verify(gateway, times(2)).sendPhotos(eq(7L), any(), anyString());
	}

	/**
	 * A message that cannot be sent is tried again where it stopped: the album already sent is not sent again, another
	 * chat's piece is still told, and after a few failures the request is closed instead of being tried for ever.
	 */
	@Test
	void aFailedMessageResumesWhereItStoppedAndNeverHoldsUpOthers(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) {
		memory.rememberExplainer(id, 7);
		memory.explainerTold(id, "EXPORTING");
		when(explainers.find(id)).thenReturn(Optional.of(view("APPROVED", List.of())));
		var carousel = new com.aifashion.export.api.ExportView(UUID.randomUUID(), "CAROUSEL", "READY", null,
				List.of(Map.of("name", "01-ex-cover.jpg")), Map.of(), null, Instant.EPOCH);
		when(exports.explainerExports(id)).thenReturn(List.of(carousel));
		when(exports.file(any(), anyString())).thenAnswer(inv -> Optional.of(new java.io.ByteArrayInputStream(new byte[] { 1 })));
		when(workArea.folder(anyString(), eq(id), eq(1))).thenReturn(tmp);
		when(workArea.save(any(), any())).thenAnswer(inv -> inv.getArgument(1));
		UUID other = UUID.randomUUID();
		memory.rememberExplainer(other, 8);
		var failed = view("FAILED", List.of());
		when(explainers.find(other)).thenReturn(Optional.of(failed));
		org.mockito.Mockito.doThrow(new com.aifashion.messenger.application.port.MessengerException("sendMediaGroup: bad", false, null))
			.when(gateway).sendDocuments(eq(7L), any(), anyString());

		chat.tick(); // album goes out
		chat.tick(); // the original files are refused
		verify(gateway, times(1)).sendPhotos(eq(7L), any(), anyString());
		assertThat(memory.told.get(id)).isEqualTo("SENT_KO_ALBUM");
		// the other chat heard about its piece although this one is stuck, whichever came first
		verify(gateway).sendText(eq(8L), org.mockito.ArgumentMatchers.contains("원고를 만들지 못했어요"), any());

		for (int i = 0; i < ExplainerChat.MAX_FAILURES; i++) {
			chat.tick();
		}
		verify(gateway, times(1)).sendPhotos(eq(7L), any(), anyString());
		assertThat(memory.told.get(id)).isEqualTo("FAILED");
		verify(gateway).sendText(eq(7L), org.mockito.ArgumentMatchers.contains("보내지 못했어요"), any());
	}

	/** The post button asks publishing for exactly that piece and kind; the result is told once, to the chat that asked. */
	@Test
	void postButtonPublishesAndTheResultIsToldOnce() {
		memory.rememberExplainer(id, 7);
		memory.explainerTold(id, "DELIVERED");
		var pending = new com.aifashion.publishing.api.PostView(UUID.randomUUID(), id, "REEL", "PENDING", null, null, Instant.EPOCH);
		when(publishing.request(id, "REEL")).thenReturn(pending);

		assertThat(chat.button(7, ExplainerChat.POST_REEL + id)).isTrue();
		verify(publishing).request(id, "REEL");
		// someone else's chat cannot post this piece
		chat.button(8, ExplainerChat.POST_CAROUSEL + id);
		verify(publishing, never()).request(id, "CAROUSEL");

		var done = new com.aifashion.publishing.api.PostView(pending.id(), id, "REEL", "PUBLISHED", "https://www.instagram.com/reel/x/", null, Instant.EPOCH);
		when(publishing.unannounced()).thenReturn(List.of(done));
		chat.tick();
		verify(gateway).sendText(eq(7L), eq("릴스를 인스타그램에 올렸어요.\nhttps://www.instagram.com/reel/x/"), any());
		verify(publishing).announced(pending.id());
	}

	/** A piece asked for with /post is settled by rule instead of asking; when the rules stop, the usual questions are sent. */
	@Test
	void requestedPieceIsReviewedAutomatically() {
		memory.rememberExplainer(id, 7);
		when(auto.owns(id)).thenReturn(true);
		when(explainers.find(id)).thenReturn(Optional.of(view("REVIEW", List.of("s02-1"))));
		when(auto.review(any())).thenReturn(new AutoMaker.Review(AutoMaker.Outcome.WAITING, ""));
		chat.tick();
		verify(gateway, never()).sendText(anyLong(), anyString(), any());

		when(auto.review(any())).thenReturn(new AutoMaker.Review(AutoMaker.Outcome.APPROVED, "자동 검토: 고침 1"));
		chat.tick();
		verify(gateway).sendText(eq(7L), eq("자동 검토: 고침 1"), any());
		assertThat(memory.told.get(id)).isNull();

		when(auto.review(any())).thenReturn(new AutoMaker.Review(AutoMaker.Outcome.STOPPED, "틀림으로 표시된 내용이 있어요"));
		chat.tick();
		verify(gateway).sendText(eq(7L), org.mockito.ArgumentMatchers.contains("자동으로 마치지 못했어요"), any());
		assertThat(memory.told.get(id)).isEqualTo("REVIEW");
	}

	@Test
	void postStartsAPieceForTheAskingChatOrSaysThePoolIsEmpty() {
		when(auto.start("로퍼의 종류", 7L)).thenReturn(Optional.of(new AutoMaker.Started(id, "로퍼의 종류")));
		chat.post(7, "로퍼의 종류");
		verify(gateway).sendText(eq(7L), org.mockito.ArgumentMatchers.contains("'로퍼의 종류' 글을 만들고 있어요"), any());
		when(auto.start("", 7L)).thenReturn(Optional.empty());
		chat.post(7, "");
		verify(gateway).sendText(eq(7L), org.mockito.ArgumentMatchers.contains("주제 풀이 비었어요"), any());
	}

	@Test
	void otherButtonsAreNotOurs() {
		assertThat(chat.button(7, "size:abc:M")).isFalse();
	}

}
