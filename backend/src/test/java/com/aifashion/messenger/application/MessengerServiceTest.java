package com.aifashion.messenger.application;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.analysis.api.Analyses;
import com.aifashion.analysis.api.AnalysisView;
import com.aifashion.export.api.ExportCommands;
import com.aifashion.export.api.ExportView;
import com.aifashion.generation.api.Generation;
import com.aifashion.generation.api.GenerationCommands;
import com.aifashion.generation.api.GenerationView;
import com.aifashion.generation.api.AssetView;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.lookbook.api.LookbookView;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.Lookbooks;
import com.aifashion.messenger.application.port.MessengerGateway;
import com.aifashion.messenger.application.port.BotSessionRepository;
import com.aifashion.messenger.application.port.MessengerException;
import com.aifashion.messenger.config.MessengerProperties;
import com.aifashion.messenger.domain.BotSession;
import com.aifashion.messenger.domain.Mode;
import com.aifashion.messenger.domain.Stage;
import com.aifashion.platform.codex.CodexUsage;
import com.aifashion.platform.storage.WorkArea;
import com.aifashion.styling.api.Stylings;
import com.aifashion.styling.api.StylingView;
import com.aifashion.wardrobe.api.GarmentView;
import com.aifashion.wardrobe.api.Wardrobe;

import com.aifashion.analysis.api.SizeChartRead;
import com.aifashion.analysis.api.SizeChartView;
import com.aifashion.analysis.api.SizeCharts;
import com.aifashion.messenger.application.port.ChatMemory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;

class MessengerServiceTest {

	private final UUID garmentId = UUID.randomUUID();
	private final UUID lookbookId = UUID.randomUUID();
	private final MemorySessions sessions = new MemorySessions();
	private final Wardrobe wardrobe = mock(Wardrobe.class);
	private final Lookbooks lookbooks = mock(Lookbooks.class);
	private final MessengerGateway gateway = mock(MessengerGateway.class);
	private final ObjectProvider<MessengerGateway> provider = mock(ObjectProvider.class);
	private final Analyses analyses = mock(Analyses.class);
	private final Stylings stylings = mock(Stylings.class);
	private final Generation generation = mock(Generation.class);
	private final GenerationCommands generationCommands = mock(GenerationCommands.class);
	private final ExportCommands exports = mock(ExportCommands.class);
	private final Jobs jobs = mock(Jobs.class);
	private final WorkArea workArea = mock(WorkArea.class);
	private final SizeCharts sizeCharts = mock(SizeCharts.class);
	private final MemoryChats memory = new MemoryChats();
	private final SizeChartChat sizeChartChat;
	private final LookbookChat lookbookChat;
	private final MessengerService service;

	MessengerServiceTest() {
		when(provider.getObject()).thenReturn(gateway);
		when(gateway.download("image")).thenReturn(new byte[] { 1, 2 });
		when(wardrobe.uploadCapture(any(), any())).thenReturn(new GarmentView(garmentId, "coat", null, null, null,
				null, null, List.of(), Instant.EPOCH));
		when(lookbooks.create(any(), any(), any(), any())).thenReturn(new LookbookView(lookbookId, "lookbook",
				garmentId, null, null, null, false, Instant.EPOCH, Instant.EPOCH));
		when(provider.getIfAvailable()).thenReturn(gateway);
		sizeChartChat = new SizeChartChat(memory, sizeCharts, wardrobe, provider);
		lookbookChat = new LookbookChat(sessions, provider, wardrobe, lookbooks, analyses, stylings, generation,
				generationCommands, exports, jobs, workArea, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), memory);
		service = new MessengerService(provider, new MessengerProperties(true, "test", List.of(1L), ""),
				mock(CodexUsage.class), lookbookChat, sizeChartChat, mock(ExplainerChat.class));
	}

	@Test
	void acceptsPhotoWithCaptionAndCancels() {
		service.onIncoming(new MessengerGateway.Incoming(1, 1, null, "출근룩", "image", null, null, null, null));
		assertThat(sessions.activeForChat(1)).isPresent();
		assertThat(sessions.activeForChat(1).orElseThrow().notes()).isEqualTo("출근룩");
		verify(wardrobe).uploadCapture(new byte[] { 1, 2 }, "출근룩");
		service.onIncoming(new MessengerGateway.Incoming(2, 1, "/cancel", null, null, null, null, null, null));
		assertThat(sessions.sessions.getFirst().stage()).isEqualTo(Stage.CANCELLED);
	}

	@Test
	void sizeChartCaptionAttachesToTheLastGarmentWithoutANewLookbook() {
		UUID chartId = UUID.randomUUID();
		service.onIncoming(new MessengerGateway.Incoming(1, 1, null, "사이즈 M", "image", null, null, null, null));
		verify(sizeCharts, never()).read(any(), any(), any());
		verify(gateway).sendText(org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.startsWith("먼저 옷 사진"), any());

		service.onIncoming(new MessengerGateway.Incoming(2, 1, null, "출근룩", "image", null, null, null, null));
		sessions.sessions.getFirst().cancel();
		when(sizeCharts.read(garmentId, new byte[] { 1, 2 }, "M")).thenReturn(chart(chartId, "PENDING", null, List.of()));
		service.onIncoming(new MessengerGateway.Incoming(3, 1, null, "사이즈 M", "image", null, null, null, null));
		verify(sizeCharts).read(garmentId, new byte[] { 1, 2 }, "M");
		assertThat(sessions.sessions).hasSize(1);
		assertThat(memory.charts).containsEntry(chartId, 1L);
	}

	@Test
	void layeringSummaryListsOnlyTightOrImpossiblePairs() {
		var ok = new com.aifashion.styling.api.OutfitView.Layering(UUID.randomUUID(), UUID.randomUUID(), "OK", List.of("가슴 여유 8cm로 넉넉해요"), List.of());
		var no = new com.aifashion.styling.api.OutfitView.Layering(UUID.randomUUID(), UUID.randomUUID(), "NO",
				List.of("코트 가슴 58 · 후드 62 → 4cm 작아서 안에 입기 어려워요"), List.of());
		var outfit = new com.aifashion.styling.api.OutfitView(UUID.randomUUID(), 2, "포레스트 그린 룩", "Forest", "", "MALE", "PROPOSED", 1,
				false, List.of(), List.of(), "", List.of(ok, no));
		when(stylings.current(lookbookId)).thenReturn(java.util.Optional.of(new com.aifashion.styling.api.StylingView(UUID.randomUUID(),
				lookbookId, 1, "WARDROBE", false, null, "PROPOSED", null, null, List.of(outfit))));
		assertThat(lookbookChat.layeringSummary(lookbookId)).isEqualTo("02 포레스트 그린 룩: 겹쳐 입기 어려워요 — 코트 가슴 58 · 후드 62 → 4cm 작아서 안에 입기 어려워요");
	}

	@Test
	void closetCaptionKeepsTheGarmentOnly() {
		when(wardrobe.registerOwned(any(), any())).thenReturn(new GarmentView(garmentId, "coat", null, null, null, null,
				null, List.of(), Instant.EPOCH));
		service.onIncoming(new MessengerGateway.Incoming(1, 1, null, "옷장 겨울 코트", "image", null, null, null, null));
		verify(wardrobe).registerOwned(new byte[] { 1, 2 }, "겨울 코트");
		assertThat(sessions.sessions).isEmpty();
		assertThat(memory.lastGarment(1)).contains(garmentId);
	}

	@Test
	void sizeButtonPicksTheBoughtSizeOnlyForTheAskingChat() {
		UUID chartId = UUID.randomUUID();
		memory.rememberSizeChart(chartId, 1);
		when(sizeCharts.find(chartId)).thenReturn(java.util.Optional.of(chart(chartId, "READY", null, List.of())));
		when(sizeCharts.chooseSize(chartId, "L")).thenReturn(chart(chartId, "CONFIRMED", "L", List.of()));
		service.onIncoming(new MessengerGateway.Incoming(1, 1, null, null, null, null, null, "cb", "size:" + chartId + ":L"));
		verify(sizeCharts).chooseSize(chartId, "L");
		verify(gateway).sendText(org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.startsWith("L 사이즈로 저장"), any());
	}

	@Test
	void readChartIsReportedWithReasonsAndButtons() {
		UUID chartId = UUID.randomUUID();
		memory.rememberSizeChart(chartId, 1);
		when(sizeCharts.find(chartId)).thenReturn(java.util.Optional.of(chart(chartId, "NEEDS_REVIEW", "M",
				List.of("S1:RANGE:M/CHEST=109.0"))));
		sizeChartChat.on(new SizeChartRead(chartId, garmentId, "NEEDS_REVIEW"));
		var text = org.mockito.ArgumentCaptor.forClass(String.class);
		@SuppressWarnings("unchecked")
		org.mockito.ArgumentCaptor<List<List<MessengerGateway.Button>>> buttons = org.mockito.ArgumentCaptor.forClass(List.class);
		verify(gateway).sendText(org.mockito.ArgumentMatchers.eq(1L), text.capture(), buttons.capture());
		assertThat(text.getValue()).contains("숫자가 이상해요 (M/가슴=109.0)").contains("M  총장 70 · 가슴 54.5");
		assertThat(buttons.getValue().getFirst()).extracting(MessengerGateway.Button::data)
			.containsExactly("size:" + chartId + ":S", "size:" + chartId + ":M");
	}

	private SizeChartView chart(UUID id, String status, String owned, List<String> warnings) {
		return new SizeChartView(id, garmentId, UUID.randomUUID(), status, List.of(
				new SizeChartView.MeasuredSize("S", java.util.Map.of("LENGTH", 68.0, "CHEST", 52.0)),
				new SizeChartView.MeasuredSize("M", java.util.Map.of("LENGTH", 70.0, "CHEST", 54.5)),
				new SizeChartView.MeasuredSize("L", java.util.Map.of("LENGTH", 72.0, "CHEST", 57.0))).subList(0,
						status.equals("NEEDS_REVIEW") ? 2 : 3), owned, warnings, false, "m", null, null, Instant.EPOCH);
	}

	public static class MemoryChats implements ChatMemory {

		final java.util.Map<Long, UUID> garments = new java.util.HashMap<>();
		final java.util.Map<UUID, Long> charts = new java.util.HashMap<>();

		@Override
		public java.util.Optional<UUID> lastGarment(long chatId) {
			return java.util.Optional.ofNullable(garments.get(chatId));
		}

		@Override
		public void rememberGarment(long chatId, UUID garmentId) {
			garments.put(chatId, garmentId);
		}

		@Override
		public void rememberSizeChart(UUID sizeChartId, long chatId) {
			charts.put(sizeChartId, chatId);
		}

		@Override
		public java.util.Optional<Long> chatOfSizeChart(UUID sizeChartId) {
			return java.util.Optional.ofNullable(charts.get(sizeChartId));
		}

		final java.util.Map<UUID, Long> explainers = new java.util.HashMap<>();
		final java.util.Map<UUID, String> told = new java.util.HashMap<>();

		@Override
		public void rememberExplainer(UUID explainerId, long chatId) {
			explainers.put(explainerId, chatId);
		}

		@Override
		public java.util.Optional<Long> chatOfExplainer(UUID explainerId) {
			return java.util.Optional.ofNullable(explainers.get(explainerId));
		}

		@Override
		public List<ExplainerRequest> openExplainers() {
			return explainers.entrySet().stream()
				.filter(e -> !"DELIVERED".equals(told.get(e.getKey())) && !"FAILED".equals(told.get(e.getKey())))
				.map(e -> new ExplainerRequest(e.getKey(), e.getValue(), told.get(e.getKey())))
				.toList();
		}

		@Override
		public void explainerTold(UUID explainerId, String status) {
			told.put(explainerId, status);
		}

	}

	@Test
	void ignoresUnlistedChatExceptStart() {
		service.onIncoming(new MessengerGateway.Incoming(1, 2, null, null, "image", null, null, null, null));
		assertThat(sessions.sessions).isEmpty();
		service.onIncoming(new MessengerGateway.Incoming(2, 2, "/start", null, null, null, null, null, null));
		verify(gateway).sendText(2, "당신의 chat id: 2 (설정에 추가하세요)", List.of());
	}

	@Test
	void retryableMessengerErrorKeepsSessionForNextTick() {
		BotSession session = readySession(Mode.AUTO);
		Optional<AnalysisView> analysis = analyses.latest(garmentId);
		when(analyses.latest(garmentId)).thenThrow(new MessengerException("temporary", true, null))
				.thenReturn(analysis);
		service.tick();
		assertThat(session.active()).isTrue();
		service.tick();
		assertThat(session.active()).isTrue();
		verify(exports).compose(lookbookId);
	}

	@Test
	void finalApprovalButtonAllowsComposition() {
		BotSession session = readySession(Mode.CONFIRM);
		service.tick();
		assertThat(session.pendingQuestion()).isEqualTo("review");
		service.onIncoming(new MessengerGateway.Incoming(2, 1, null, null, null, null, null,
				"callback", "review:approve"));
		assertThat(session.finalApproved()).isTrue();
		service.tick();
		verify(exports).compose(lookbookId);
	}

	@Test
	void deliveryResumesAfterDocumentsFailureWithoutRepeatingAlbum() {
		BotSession session = readySession(Mode.AUTO);
		when(lookbooks.find(lookbookId)).thenReturn(Optional.of(new LookbookView(lookbookId, "lookbook", garmentId,
				LookbookStatus.COMPOSED, null, null, false, Instant.EPOCH, Instant.EPOCH)));
		List<Map<String, Object>> files = new ArrayList<>();
		for (int i = 0; i < 9; i++) {
			files.add(Map.of("name", i + ".jpg"));
			when(exports.file(any(), org.mockito.ArgumentMatchers.eq(i + ".jpg")))
					.thenReturn(Optional.of(new ByteArrayInputStream(new byte[] { 1 })));
		}
		when(exports.file(any(), org.mockito.ArgumentMatchers.eq("reel.mp4")))
				.thenReturn(Optional.of(new ByteArrayInputStream(new byte[] { 1 })));
		UUID carouselId = UUID.randomUUID();
		UUID reelId = UUID.randomUUID();
		when(exports.exports(lookbookId)).thenReturn(List.of(
				new ExportView(carouselId, "CAROUSEL", "READY", null, files, Map.of(), null, Instant.EPOCH),
				new ExportView(reelId, "REEL", "READY", null, List.of(Map.of("name", "reel.mp4")), Map.of(), null, Instant.EPOCH)));
		Path folder = Path.of("/tmp/messenger-test");
		when(workArea.folder("messenger", session.id(), 1)).thenReturn(folder);
		when(workArea.save(any(), any())).thenAnswer(invocation -> invocation.getArgument(1));
		doThrow(new MessengerException("temporary", true, null)).doNothing()
				.when(gateway).sendDocuments(any(Long.class), any(), any());
		service.tick();
		assertThat(session.active()).isTrue();
		assertThat(session.hasDelivered(BotSession.DeliveredPart.ALBUM)).isTrue();
		service.tick();
		verify(gateway, times(1)).sendPhotos(any(Long.class), any(), any());
		verify(gateway, times(2)).sendDocuments(any(Long.class), any(), any());
		assertThat(session.stage()).isEqualTo(Stage.DELIVERED);
	}

	private BotSession readySession(Mode mode) {
		BotSession session = BotSession.start(1, lookbookId, garmentId, mode, null, Instant.EPOCH);
		sessions.insert(session);
		AnalysisView analysis = mock(AnalysisView.class);
		when(analysis.status()).thenReturn("CONFIRMED");
		when(analyses.latest(garmentId)).thenReturn(Optional.of(analysis));
		StylingView styling = mock(StylingView.class);
		when(styling.status()).thenReturn("APPROVED");
		when(styling.outfits()).thenReturn(List.of(mock(com.aifashion.styling.api.OutfitView.class)));
		when(styling.outfits().getFirst().status()).thenReturn("APPROVED");
		when(stylings.current(lookbookId)).thenReturn(Optional.of(styling));
		when(lookbooks.find(lookbookId)).thenReturn(Optional.of(new LookbookView(lookbookId, "lookbook", garmentId,
				LookbookStatus.REVIEW, null, null, false, Instant.EPOCH, Instant.EPOCH)));
		UUID assetId = UUID.randomUUID();
		AssetView asset = mock(AssetView.class);
		when(asset.id()).thenReturn(assetId);
		when(asset.createdAt()).thenReturn(Instant.EPOCH);
		when(asset.quality()).thenReturn(mock(com.aifashion.quality.api.ReportView.class));
		GenerationView.Model model = new GenerationView.Model(UUID.randomUUID(), "A", "READY", null, assetId, List.of(asset));
		GenerationView.Look look = new GenerationView.Look(UUID.randomUUID(), 1, "look", "A", assetId, List.of(asset));
		when(generation.view(lookbookId)).thenReturn(new GenerationView(lookbookId, "REVIEW", List.of(model),
				List.of(look), List.of(asset), 0));
		when(jobs.forLookbook(lookbookId)).thenReturn(List.of());
		when(exports.exports(lookbookId)).thenReturn(List.of());
		return session;
	}

	private static class MemorySessions implements BotSessionRepository {
		final List<BotSession> sessions = new ArrayList<>();
		Mode mode = Mode.AUTO;
		long offset;
		public void insert(BotSession session) { sessions.add(session); }
		public void update(BotSession session) { session.incrementVersion(); }
		public List<BotSession> active() { return sessions.stream().filter(BotSession::active).toList(); }
		public Optional<BotSession> activeForChat(long chatId) {
			return active().stream().filter(s -> s.chatId() == chatId).findFirst();
		}
		public Mode mode(long chatId) { return mode; }
		public void mode(long chatId, Mode mode) { this.mode = mode; }
		public long offset() { return offset; }
		public void offset(long value) { offset = value; }
	}
}
