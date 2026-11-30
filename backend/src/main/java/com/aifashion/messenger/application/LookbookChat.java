package com.aifashion.messenger.application;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import com.aifashion.analysis.api.Analyses;
import com.aifashion.export.api.ExportCommands;
import com.aifashion.export.api.ExportView;
import com.aifashion.generation.api.Generation;
import com.aifashion.generation.api.GenerationCommands;
import com.aifashion.generation.api.GenerationView;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.lookbook.api.Lookbooks;
import com.aifashion.messenger.application.port.MessengerGateway;
import com.aifashion.messenger.application.port.MessengerException;
import com.aifashion.messenger.application.port.BotSessionRepository;
import com.aifashion.messenger.application.port.ChatMemory;
import com.aifashion.messenger.domain.Action;
import com.aifashion.messenger.domain.Autopilot;
import com.aifashion.messenger.domain.BotSession;
import com.aifashion.messenger.domain.BotSession.DeliveredPart;
import com.aifashion.messenger.domain.LookbookSnapshot;
import com.aifashion.messenger.domain.Mode;
import com.aifashion.messenger.domain.Stage;
import com.aifashion.platform.storage.WorkArea;
import com.aifashion.styling.api.Stylings;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
/**
 * The lookbook conversation: a photo starts a lookbook, each tick moves it one step (the {@link Autopilot} decides,
 * this class carries the decision out through the other modules), buttons answer its questions, and the finished
 * carousel and reel are delivered to the chat.
 */
@Service
public class LookbookChat {

	private static final Logger log = LoggerFactory.getLogger(LookbookChat.class);

	private final BotSessionRepository sessions;
	private final ObjectProvider<MessengerGateway> gateway;
	private final Wardrobe wardrobe;
	private final Lookbooks lookbooks;
	private final Analyses analyses;
	private final Stylings stylings;
	private final Generation generation;
	private final GenerationCommands generationCommands;
	private final ExportCommands exports;
	private final Jobs jobs;
	private final WorkArea workArea;
	private final Clock clock;
	private final ChatMemory memory;
	private final Autopilot autopilot = new Autopilot();

	public LookbookChat(BotSessionRepository sessions, ObjectProvider<MessengerGateway> gateway, Wardrobe wardrobe,
			Lookbooks lookbooks, Analyses analyses, Stylings stylings, Generation generation,
			GenerationCommands generationCommands, ExportCommands exports, Jobs jobs, WorkArea workArea, Clock clock,
			ChatMemory memory) {
		this.sessions = sessions;
		this.gateway = gateway;
		this.wardrobe = wardrobe;
		this.lookbooks = lookbooks;
		this.analyses = analyses;
		this.stylings = stylings;
		this.generation = generation;
		this.generationCommands = generationCommands;
		this.exports = exports;
		this.jobs = jobs;
		this.workArea = workArea;
		this.clock = clock;
		this.memory = memory;
	}

	/** A plain garment photo starts a lookbook; the caller checks first that none is {@link #running}. */
	public void start(long chatId, byte[] photo, String caption) {
		var garment = wardrobe.uploadCapture(photo, caption);
		memory.rememberGarment(chatId, garment.id());
		var lookbook = lookbooks.create("텔레그램 룩북", garment.id(), null, null);
		BotSession session = BotSession.start(chatId, lookbook.id(), garment.id(), sessions.mode(chatId), caption,
				clock.instant());
		sessions.insert(session);
		send(chatId, "접수했어요. 약 40분 걸려요.");
	}

	public boolean running(long chatId) {
		return sessions.activeForChat(chatId).isPresent();
	}

	public String status(long chatId) {
		return sessions.activeForChat(chatId).map(s -> "현재 단계: " + s.stage()).orElse("진행 중인 룩북이 없어요.");
	}

	public void mode(long chatId, Mode mode) {
		sessions.mode(chatId, mode);
	}

	public void cancel(long chatId) {
		sessions.activeForChat(chatId).ifPresent(s -> {
			s.cancel();
			save(s);
			send(chatId, "룩북을 중단했어요.");
		});
	}

	/** An answer button of the running lookbook in this chat; stale or unrelated buttons are ignored. */
	public void button(long chatId, String data) {
		sessions.activeForChat(chatId).ifPresent(s -> button(s, data));
	}

	private void button(BotSession session, String data) {
		String question = session.pendingQuestion();
		if (question == null || data == null || !data.startsWith(question + ":")) {
			return;
		}
		String value = data.substring(question.length() + 1);
		session.answer();
		switch (question) {
			case "analysis" -> {
				if (value.equals("confirm")) {
					analyses.latest(session.garmentId()).ifPresent(a -> analyses.confirmAsIs(a.id()));
				}
				else {
					analyses.reanalyze(session.garmentId());
					session.retriedAnalysis();
				}
			}
			case "outfits" -> {
				if (value.equals("approve")) {
					stylings.approveAll(session.lookbookId());
				}
				else {
					stylings.startAiFree(session.lookbookId(), session.notes());
				}
			}
			case "model" -> generationCommands.approveModel(UUID.fromString(value));
			case "review" -> {
				if (!value.equals("approve")) {
					generationCommands.regenerate(session.lookbookId(), UUID.fromString(value), null);
				}
				else {
					generation.view(session.lookbookId()).looks().stream().filter(l -> l.selectedAssetId() == null)
						.flatMap(l -> l.assets().stream().max(Comparator.comparing(a -> a.createdAt())).stream())
						.forEach(a -> generationCommands.select(a.id()));
					session.approveFinal();
				}
			}
			default -> {
				return;
			}
		}
		save(session);
	}

	/** Moves every running lookbook one step; a retryable failure waits for the next tick, others end the session. */
	public void tick() {
		for (BotSession session : sessions.active()) {
			try {
				Action action = autopilot.decide(session, snapshot(session));
				execute(session, action);
				save(session);
			}
			catch (RuntimeException e) {
				if (e instanceof OptimisticLockingFailureException || e instanceof TransientDataAccessException
						|| e instanceof MessengerException messenger && messenger.retryable()) {
					log.warn("Bot session {} will retry on next tick: {}", session.id(), e.getClass().getSimpleName());
					continue;
				}
				log.error("Bot session {} failed: {}", session.id(), e.getClass().getSimpleName());
				if (session.active()) {
					session.fail("PROCESSING_FAILED");
					save(session);
					try {
						send(session.chatId(), "작업에 실패했어요.");
					}
					catch (RuntimeException notificationFailure) {
						log.warn("Could not notify chat {} of session failure", session.chatId());
					}
				}
			}
		}
	}

	/** Outfits whose layers are tight or do not fit (SIZE-CHART.md §8); empty when all fit or sizes are unknown. */
	String layeringSummary(UUID lookbookId) {
		List<String> lines = new ArrayList<>();
		stylings.current(lookbookId).ifPresent(st -> st.outfits().forEach(o -> {
			if (o.layering() == null) {
				return;
			}
			o.layering().stream().filter(l -> !"OK".equals(l.verdict())).forEach(l -> lines.add(String.format("%02d %s: %s — %s",
					o.position(), o.titleKo(), "NO".equals(l.verdict()) ? "겹쳐 입기 어려워요" : "빠듯해요",
					String.join(", ", l.reasons()))));
		}));
		return String.join("\n", lines);
	}

	private LookbookSnapshot snapshot(BotSession session) {
		UUID id = session.lookbookId();
		var analysis = analyses.latest(session.garmentId());
		var styling = stylings.current(id);
		GenerationView generated = generation.view(id);
		List<LookbookSnapshot.Model> models = generated.models().stream().map(m -> new LookbookSnapshot.Model(
				m.selectedAssetId(), m.candidates().stream().map(a -> a.id()).toList())).toList();
		List<LookbookSnapshot.Look> looks = generated.looks().stream().map(l -> new LookbookSnapshot.Look(
				l.outfitId(), l.selectedAssetId(), l.assets().stream().max(Comparator.comparing(a -> a.createdAt()))
						.map(a -> a.id()).orElse(null), l.assets().stream().anyMatch(a -> a.quality() != null))).toList();
		List<ExportView> output = exports.exports(id);
		var pending = jobs.forLookbook(id);
		return new LookbookSnapshot(analysis.map(a -> a.status()).orElse(null), analysis.map(a -> a.id()).orElse(null),
				styling.map(s -> s.status()).orElse(null), styling.map(s -> s.outfits().stream()
						.allMatch(o -> "APPROVED".equals(o.status())) && !s.outfits().isEmpty()).orElse(false),
				lookbooks.find(id).orElseThrow().status().name(), models, looks,
				!generated.cover().isEmpty(),
				output.stream().filter(e -> e.kind().equals("CAROUSEL")).findFirst().map(e -> e.status()).orElse(null),
				output.stream().filter(e -> e.kind().equals("REEL")).findFirst().map(e -> e.status()).orElse(null),
				pending.stream().anyMatch(j -> j.status() == JobStatus.BLOCKED_QUOTA),
				pending.stream().filter(j -> j.status() == JobStatus.FAILED).findFirst()
						.map(j -> j.lastErrorCode() == null ? "JOB_FAILED" : j.lastErrorCode()).orElse(null));
	}

	private void execute(BotSession s, Action action) {
		UUID id = s.lookbookId();
		if (action instanceof Action.ConfirmAnalysis a) {
			analyses.confirmAsIs(a.analysisId());
		}
		else if (action instanceof Action.Reanalyze) {
			analyses.reanalyze(s.garmentId());
			s.retriedAnalysis();
		}
		else if (action instanceof Action.StartStyling a) {
			stylings.startAiFree(id, a.notes());
			s.advanceTo(Stage.STYLING);
		}
		else if (action instanceof Action.ApproveOutfits) {
			stylings.approveAll(id);
			String layering = layeringSummary(id);
			if (!layering.isEmpty()) {
				send(s.chatId(), "레이어드 확인:\n" + layering);
			}
		}
		else if (action instanceof Action.StartModel) {
			generationCommands.startModel(id);
			s.advanceTo(Stage.MODEL);
		}
		else if (action instanceof Action.ApproveModel a) {
			generationCommands.approveModel(a.assetId());
		}
		else if (action instanceof Action.GenerateLooks) {
			generationCommands.generateLooks(id);
			s.advanceTo(Stage.GENERATING);
		}
		else if (action instanceof Action.SelectAsset a) {
			generationCommands.select(a.assetId());
			s.advanceTo(Stage.REVIEW);
		}
		else if (action instanceof Action.Compose) {
			exports.compose(id);
			s.advanceTo(Stage.RENDERING);
		}
		else if (action instanceof Action.RequestExport a) {
			exports.requestExport(id, a.kind());
		}
		else if (action instanceof Action.Deliver) {
			deliver(s);
			s.deliver();
		}
		else if (action instanceof Action.Ask a) {
			if (a.questionKey().equals("review")) {
				Path folder = workArea.folder("messenger-review", s.id(), 1);
				List<Path> preview = generation.view(id).looks().stream()
						.map(l -> l.assets().stream()
								.filter(asset -> asset.id().equals(l.selectedAssetId()))
								.findFirst().or(() -> l.assets().stream().max(Comparator.comparing(asset -> asset.createdAt())))
								.flatMap(asset -> generation.imageFile(asset.id(), folder)))
						.flatMap(java.util.Optional::stream).toList();
				if (!preview.isEmpty()) {
					gateway.getObject().sendPhotos(s.chatId(), preview, "완성 사진 미리보기");
				}
			}
			List<MessengerGateway.Button> buttons = a.buttons().stream()
					.map(b -> new MessengerGateway.Button(b.label(), a.questionKey() + ":" + b.value())).toList();
			List<List<MessengerGateway.Button>> rows = new ArrayList<>();
			if (a.questionKey().equals("review")) {
				rows.add(List.of(buttons.getFirst()));
				for (int i = 1; i < buttons.size(); i += 3) {
					rows.add(buttons.subList(i, Math.min(i + 3, buttons.size())));
				}
			}
			else {
				rows.add(buttons);
			}
			String text = a.text();
			if (a.questionKey().equals("outfits")) {
				String layering = layeringSummary(id);
				text = layering.isEmpty() ? text : text + "\n\n레이어드 확인:\n" + layering;
			}
			gateway.getObject().sendText(s.chatId(), text, rows);
			s.ask(a.questionKey());
		}
		else if (action instanceof Action.Notify a) {
			send(s.chatId(), a.text());
			s.notice(a.noticeKey());
		}
		else if (action instanceof Action.Fail a) {
			s.fail(a.reason());
			save(s);
			send(s.chatId(), "작업에 실패했어요: " + a.reason());
		}
	}

	private void deliver(BotSession session) {
		List<ExportView> outputs = exports.exports(session.lookbookId());
		ExportView carousel = outputs.stream().filter(e -> e.kind().equals("CAROUSEL") && e.status().equals("READY"))
				.findFirst().orElseThrow();
		ExportView reel = outputs.stream().filter(e -> e.kind().equals("REEL") && e.status().equals("READY"))
				.findFirst().orElseThrow();
		Path folder = workArea.folder("messenger", session.id(), 1);
		List<Path> photos = new ArrayList<>();
		for (var file : carousel.files()) {
			String name = String.valueOf(file.get("name"));
			if (name.endsWith(".jpg")) {
				photos.add(copy(carousel.id(), name, folder));
			}
		}
		photos.sort(Comparator.comparing(path -> path.getFileName().toString()));
		if (photos.isEmpty()) {
			throw new IllegalStateException("carousel images required");
		}
		Path video = reel.files().stream().map(f -> String.valueOf(f.get("name"))).filter(n -> n.endsWith(".mp4"))
				.findFirst().map(n -> copy(reel.id(), n, folder)).orElseThrow();
		if (!session.hasDelivered(DeliveredPart.ALBUM)) {
			gateway.getObject().sendPhotos(session.chatId(), photos, "완성된 룩북");
			session.delivered(DeliveredPart.ALBUM);
			save(session);
		}
		if (!session.hasDelivered(DeliveredPart.FILES)) {
			gateway.getObject().sendDocuments(session.chatId(), photos, "원본 사진");
			session.delivered(DeliveredPart.FILES);
			save(session);
		}
		if (!session.hasDelivered(DeliveredPart.VIDEO)) {
			gateway.getObject().sendVideo(session.chatId(), video, "릴스");
			session.delivered(DeliveredPart.VIDEO);
			save(session);
		}
		send(session.chatId(), "인스타그램 업로드 시 AI 정보 라벨을 켜 주세요.");
	}

	private Path copy(UUID exportId, String name, Path folder) {
		try (InputStream in = exports.file(exportId, name).orElseThrow()) {
			Path target = folder.resolve(name).normalize();
			if (!target.getParent().equals(folder)) {
				throw new IllegalArgumentException("invalid output filename");
			}
			return workArea.save(in, target);
		}
		catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private void send(long chatId, String message) {
		gateway.getObject().sendText(chatId, message, List.of());
	}

	private void save(BotSession session) {
		session.updated(clock.instant());
		sessions.update(session);
	}
}
