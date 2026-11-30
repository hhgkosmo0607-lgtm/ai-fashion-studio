package com.aifashion.messenger.application;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.explainer.api.Explainers;
import com.aifashion.export.api.ExportCommands;
import com.aifashion.export.api.ExportView;
import com.aifashion.messenger.application.port.ChatMemory;
import com.aifashion.messenger.application.port.MessengerGateway;
import com.aifashion.messenger.domain.PhotoIntent;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.storage.WorkArea;
import com.aifashion.publishing.api.PostView;
import com.aifashion.publishing.api.Publishing;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * F11 over Telegram (EXPLAINER.md §2): start with /explain or a "설명 ..." caption, hear when the draft is checked,
 * confirm or delete flagged items with buttons, approve. Rewriting sentences stays on the web.
 */
@Service
public class ExplainerChat {

	static final String ITEM = "ex:";
	static final String APPROVE = "exok:";
	/** "Post this to Instagram": the carousel, or the reel, of one piece. Pressing it is the go-ahead. */
	static final String POST_CAROUSEL = "igc:";
	static final String POST_REEL = "igr:";
	private static final int MAX_ITEMS_IN_CHAT = 8;
	private static final Map<String, String> VERDICT_KO = Map.of("CHECK", "확인 필요", "WRONG", "틀림");

	/**
	 * After approval a piece is sent in parts; each marker says which message went out last. One message per step, saved
	 * right after it is sent: a failure in the middle resumes at that message instead of sending the album again.
	 */
	static final String EXPORTING = "EXPORTING";
	static final String SENT_KO_ALBUM = "SENT_KO_ALBUM";
	static final String SENT_KO_FILES = "SENT_KO_FILES";
	static final String SENT_KOREAN = "SENT_KO";
	static final String SENT_REEL_VIDEO = "SENT_REEL_VIDEO";
	static final String SENT_REEL = "SENT_REEL";
	static final String SENT_ZH_ALBUM = "SENT_ZH_ALBUM";
	static final String SENT_ZH_FILES = "SENT_ZH_FILES";
	static final String DELIVERED = "DELIVERED";
	private static final java.util.Set<String> DELIVERING = java.util.Set.of(EXPORTING, SENT_KO_ALBUM, SENT_KO_FILES,
			SENT_KOREAN, SENT_REEL_VIDEO, SENT_REEL, SENT_ZH_ALBUM, SENT_ZH_FILES);

	/** A request that fails this many ticks in a row is closed with a note; it would otherwise be tried for ever. */
	static final int MAX_FAILURES = 5;
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ExplainerChat.class);
	private final Map<UUID, Integer> failures = new java.util.concurrent.ConcurrentHashMap<>();
	private final Map<UUID, java.time.Instant> pausedUntil = new java.util.concurrent.ConcurrentHashMap<>();

	private final Explainers explainers;
	private final ChatMemory memory;
	private final Wardrobe wardrobe;
	private final ExportCommands exports;
	private final WorkArea workArea;
	private final ObjectProvider<MessengerGateway> gateway;
	private final AutoMaker auto;
	private final Publishing publishing;
	private final java.time.Clock clock;

	ExplainerChat(Explainers explainers, ChatMemory memory, Wardrobe wardrobe, ExportCommands exports, WorkArea workArea,
			ObjectProvider<MessengerGateway> gateway, AutoMaker auto, Publishing publishing, java.time.Clock clock) {
		this.clock = clock;
		this.auto = auto;
		this.publishing = publishing;
		this.explainers = explainers;
		this.memory = memory;
		this.wardrobe = wardrobe;
		this.exports = exports;
		this.workArea = workArea;
		this.gateway = gateway;
	}

	/**
	 * "/post" or "/post 주제": make a piece without asking back and send it when it is done. Without a topic the next
	 * one from the pool is used.
	 */
	public void post(long chatId, String topic) {
		Optional<AutoMaker.Started> started;
		try {
			started = auto.start(topic, chatId);
		}
		catch (DomainException e) {
			if (!"AUTO_BUSY".equals(e.code())) {
				throw e;
			}
			send(chatId, "이미 만들고 있는 자동 글이 있어요. 그 글의 원고와 검증이 끝난 뒤 다시 보내 주세요.", List.of());
			return;
		}
		if (started.isEmpty()) {
			send(chatId, "주제 풀이 비었어요. '/post 주제'처럼 주제를 함께 보내거나 웹 앱의 '옷 정보'에서 주제를 넣어 주세요.", List.of());
			return;
		}
		send(chatId, "'" + started.get().topic() + "' 글을 만들고 있어요. 원고·검증·사진까지 10~20분쯤 걸리고, 다 되면 캐러셀·릴스·중국어판을 차례로 보내 드릴게요.",
				List.of());
	}

	/** "/explain 트윌과 헤링본" */
	public void start(long chatId, String topic, UUID garmentId) {
		if (topic == null || topic.isBlank()) {
			send(chatId, "주제를 함께 적어 주세요. 예: /explain 트윌과 헤링본의 차이", List.of());
			return;
		}
		ExplainerView created = explainers.create(topic, garmentId);
		explainers.requestWriting(created.id());
		memory.rememberExplainer(created.id(), chatId);
		send(chatId, "원고를 쓰고 있어요. 다른 AI가 사실 확인까지 마치면 알려 드릴게요 (몇 분).", List.of());
	}

	/** Photo with "설명 ..." caption: keep the garment and explain the topic (or its material) about it. */
	public void startWithPhoto(long chatId, byte[] photo, PhotoIntent intent) {
		var garment = wardrobe.uploadCapture(photo, intent.note());
		memory.rememberGarment(chatId, garment.id());
		start(chatId, intent.note() == null ? "이 옷의 소재와 특징" : intent.note(), garment.id());
	}

	/**
	 * Called on every poll tick: report status changes of open requests. Each request stands alone: one that cannot be
	 * told (the chat refused a message, a file is gone) is tried again a few times and then closed, and never holds up
	 * the others. When the chat service says "slow down", that request waits for as long as it asked.
	 */
	public void tick() {
		tellPosts();
		for (ChatMemory.ExplainerRequest r : memory.openExplainers()) {
			UUID id = r.explainerId();
			java.time.Instant wait = pausedUntil.get(id);
			if (wait != null && wait.isAfter(clock.instant())) {
				continue;
			}
			try {
				follow(r);
				failures.remove(id);
				pausedUntil.remove(id);
			}
			catch (RuntimeException e) {
				if (e instanceof com.aifashion.messenger.application.port.MessengerException m && m.retryAfter() != null) {
					pausedUntil.put(id, clock.instant().plus(m.retryAfter()));
					continue;
				}
				int count = failures.merge(id, 1, Integer::sum);
				log.warn("could not follow up on piece {} ({} of {})", id, count, MAX_FAILURES, e);
				if (count >= MAX_FAILURES) {
					failures.remove(id);
					memory.explainerTold(id, "FAILED");
					try {
						send(r.chatId(), "이 글은 여기로 보내지 못했어요. 웹 앱의 '옷 정보'에서 받을 수 있어요.", List.of());
					}
					catch (RuntimeException ignored) {
						// the chat itself is the problem; the piece is still in the web app
					}
				}
			}
		}
	}

	private void follow(ChatMemory.ExplainerRequest r) {
		ExplainerView v = explainers.find(r.explainerId()).orElse(null);
		if (v == null) {
			return;
		}
		if (r.lastStatus() != null && DELIVERING.contains(r.lastStatus())) {
			if ("APPROVED".equals(v.status())) {
				deliverNext(r, v);
			}
			else {
				// edited again after approval on the web: wait for the next approval
				memory.explainerTold(r.explainerId(), v.status());
			}
			return;
		}
		if (v.status().equals(r.lastStatus())) {
			return;
		}
		if ("REVIEW".equals(v.status()) && auto.owns(v.id())) {
			// a piece made on request ("/post") is settled by rule; a person is asked only when the rules stop
			AutoMaker.Review settled = auto.review(v);
			if (settled.outcome() == AutoMaker.Outcome.STOPPED) {
				send(r.chatId(), "자동으로 마치지 못했어요 (" + settled.note() + "). 아래 항목을 정한 뒤 [이대로 완성]을 누르면 사진은 그대로 써서 마쳐요.", List.of());
				review(r.chatId(), explainers.find(v.id()).orElse(v));
				memory.explainerTold(r.explainerId(), v.status());
			}
			else if (settled.outcome() == AutoMaker.Outcome.APPROVED) {
				send(r.chatId(), settled.note(), List.of());
			}
			return;
		}
		switch (v.status()) {
			case "REVIEW" -> review(r.chatId(), v);
			case "APPROVED" -> {
				startCarousel(r.chatId(), v.id());
				return;
			}
			case "FAILED" -> send(r.chatId(), "원고를 만들지 못했어요 (" + v.failure() + "). /explain 으로 다시 시도해 주세요.", List.of());
			default -> {
			}
		}
		memory.explainerTold(r.explainerId(), v.status());
	}

	/** @return true when the button belonged to an explainer */
	public boolean button(long chatId, String data) {
		if (data == null || !(data.startsWith(ITEM) || data.startsWith(APPROVE) || data.startsWith(POST_CAROUSEL)
				|| data.startsWith(POST_REEL))) {
			return false;
		}
		try {
			if (data.startsWith(POST_CAROUSEL) || data.startsWith(POST_REEL)) {
				post(chatId, UUID.fromString(data.substring(POST_CAROUSEL.length())), data.startsWith(POST_REEL) ? "REEL" : "CAROUSEL");
				return true;
			}
			if (data.startsWith(APPROVE)) {
				UUID id = UUID.fromString(data.substring(APPROVE.length()));
				if (owned(id, chatId)) {
					try {
						// the chat has no photo picker: the photos that are there are used
						auto.finish(id);
					}
					catch (DomainException e) {
						if (!"PHOTOS_NOT_READY".equals(e.code())) {
							throw e;
						}
						send(chatId, "사진을 아직 만들고 있어요. 조금 뒤에 다시 눌러 주세요.", List.of());
						return true;
					}
					startCarousel(chatId, id);
				}
				return true;
			}
			String[] parts = data.substring(ITEM.length()).split(":");
			if (parts.length != 3) {
				return true;
			}
			UUID id = UUID.fromString(parts[0]);
			if (!owned(id, chatId)) {
				return true;
			}
			ExplainerView v = explainers.decide(id, parts[1], "D".equals(parts[2]) ? "DELETE" : "KEEP_CONFIRMED");
			review(chatId, v);
		}
		catch (IllegalArgumentException | DomainException e) {
			send(chatId, "처리하지 못했어요. 웹 앱의 '옷 정보'에서 확인해 주세요.", List.of());
		}
		return true;
	}

	private void post(long chatId, UUID explainerId, String kind) {
		if (!owned(explainerId, chatId)) {
			return;
		}
		String what = "REEL".equals(kind) ? "릴스" : "캐러셀";
		try {
			PostView post = publishing.request(explainerId, kind);
			send(chatId, switch (post.status()) {
				case "PUBLISHED" -> "이 " + what + "는 이미 올렸어요." + (post.permalink() == null ? "" : "\n" + post.permalink());
				default -> what + "를 인스타그램에 올리고 있어요. 끝나면 알려 드릴게요.";
			}, List.of());
		}
		catch (DomainException e) {
			send(chatId, switch (e.code()) {
				case "PUBLISHING_NOT_CONFIGURED" -> "인스타그램 게시가 아직 설정되지 않았어요 (.env).";
				case "EXPORT_NOT_READY" -> what + " 파일이 아직 없어요. 웹 앱에서 다시 만들어 주세요.";
				default -> "지금은 올릴 수 없어요. 글이 승인된 상태인지 웹 앱에서 확인해 주세요.";
			}, List.of());
		}
	}

	/** Tells the chat that asked how each post ended. Posts asked for on the web are shown there. */
	private void tellPosts() {
		for (PostView post : publishing.unannounced()) {
			try {
				memory.chatOfExplainer(post.explainerId()).ifPresent(chatId -> {
					String what = "REEL".equals(post.kind()) ? "릴스" : "캐러셀";
					send(chatId, "PUBLISHED".equals(post.status())
							? what + "를 인스타그램에 올렸어요." + (post.permalink() == null ? "" : "\n" + post.permalink())
							: what + "를 올리지 못했어요 (" + post.failure() + "). 버튼을 다시 누르면 다시 시도해요.", List.of());
				});
				failures.remove(post.id());
			}
			catch (RuntimeException e) {
				// tried again on the next tick; after a few failures the result is left to the web app
				if (failures.merge(post.id(), 1, Integer::sum) < MAX_FAILURES) {
					log.warn("could not tell the chat about post {}", post.id(), e);
					continue;
				}
				failures.remove(post.id());
			}
			publishing.announced(post.id());
		}
	}

	private List<List<MessengerGateway.Button>> postButton(String prefix, String label, UUID explainerId) {
		return publishing.available() ? List.of(List.of(new MessengerGateway.Button(label, prefix + explainerId))) : List.of();
	}

	private void review(long chatId, ExplainerView v) {
		int slides = v.manuscript() == null ? 0 : v.manuscript().slides().size();
		if (v.pending().isEmpty()) {
			send(chatId, "'" + v.topic() + "' " + slides + "장 원고가 준비됐어요. 확인할 항목이 없어요.",
					List.of(List.of(new MessengerGateway.Button("이대로 완성", APPROVE + v.id()))));
			return;
		}
		Map<String, ExplainerView.ItemView> items = new java.util.HashMap<>();
		explainers.items(v.id()).forEach(entry -> items.put(entry.id(), entry));
		StringBuilder text = new StringBuilder("'" + v.topic() + "' " + slides + "장 원고. 확인할 항목 " + v.pending().size() + "개:\n");
		List<List<MessengerGateway.Button>> buttons = new ArrayList<>();
		int n = 0;
		for (String item : v.pending()) {
			if (n == MAX_ITEMS_IN_CHAT) {
				text.append("\n나머지는 웹 앱의 '옷 정보'에서 확인해 주세요.");
				break;
			}
			n++;
			var finding = v.findings().get(item);
			String verdict = finding == null ? "새로 바뀐 곳" : VERDICT_KO.getOrDefault(finding.verdict(), "관리법 확인");
			text.append("\n").append(n).append(". [").append(verdict).append("] ").append((items.containsKey(item) ? items.get(item).text() : item));
			if (finding != null && finding.reason() != null && !finding.reason().isBlank()) {
				text.append("\n   → ").append(finding.reason());
			}
			List<MessengerGateway.Button> row = new ArrayList<>();
			row.add(new MessengerGateway.Button(n + " 확인함", ITEM + v.id() + ":" + item + ":K"));
			if (items.containsKey(item) && items.get(item).deletable()) {
				row.add(new MessengerGateway.Button(n + " 삭제", ITEM + v.id() + ":" + item + ":D"));
			}
			buttons.add(row);
		}
		text.append("\n\n문장을 고쳐 쓰려면 웹 앱에서 해 주세요.");
		send(chatId, text.toString(), buttons);
	}

	/** Approved: compose the pages and render the carousel and the reel; the next ticks deliver them. */
	private void startCarousel(long chatId, UUID explainerId) {
		exports.composeExplainer(explainerId);
		exports.requestExplainerExport(explainerId, "CAROUSEL");
		exports.requestExplainerExport(explainerId, "REEL");
		memory.explainerTold(explainerId, EXPORTING);
		send(chatId, "완성했어요. 캐러셀과 릴스를 만들고 있어요 (2분쯤).", List.of());
	}

	private java.util.Optional<ExportView> latest(UUID explainerId, String kind) {
		return exports.explainerExports(explainerId).stream().filter(e -> kind.equals(e.kind()))
			.max(Comparator.comparing(ExportView::createdAt));
	}

	private static boolean settled(java.util.Optional<ExportView> export) {
		return export.isPresent() && ("READY".equals(export.get().status()) || "FAILED".equals(export.get().status()));
	}

	/**
	 * Sends the next part that is ready: the Korean carousel with its caption, then the reel, then the Chinese
	 * carousel with its caption. A part that failed is skipped with a line saying so; the Korean carousel is the
	 * only one whose failure ends the delivery.
	 */
	private void deliverNext(ChatMemory.ExplainerRequest r, ExplainerView v) {
		MessengerGateway chat = gateway.getIfAvailable();
		if (chat == null) {
			return;
		}
		long chatId = r.chatId();
		switch (r.lastStatus()) {
			case EXPORTING -> {
				var carousel = latest(v.id(), "CAROUSEL");
				if (!settled(carousel)) {
					return;
				}
				if ("FAILED".equals(carousel.get().status())) {
					send(chatId, "캐러셀을 만들지 못했어요. 웹 앱의 '옷 정보'에서 다시 만들어 주세요.", List.of());
					memory.explainerTold(v.id(), "FAILED");
					return;
				}
				List<Path> photos = pages(carousel.get(), "messenger-explainer", v.id());
				if (photos.isEmpty()) {
					return;
				}
				chat.sendPhotos(chatId, photos, "'" + v.topic() + "' " + photos.size() + "장");
				memory.explainerTold(v.id(), SENT_KO_ALBUM);
			}
			case SENT_KO_ALBUM -> {
				var carousel = latest(v.id(), "CAROUSEL").filter(c -> "READY".equals(c.status()));
				carousel.map(c -> pages(c, "messenger-explainer", v.id())).filter(photos -> !photos.isEmpty())
					.ifPresent(photos -> chat.sendDocuments(chatId, photos, "원본 사진"));
				memory.explainerTold(v.id(), SENT_KO_FILES);
			}
			case SENT_KO_FILES -> {
				latest(v.id(), "CAROUSEL").filter(c -> "READY".equals(c.status())).flatMap(this::caption)
					.ifPresent(text -> send(chatId, text, List.of()));
				memory.explainerTold(v.id(), SENT_KOREAN);
				if (publishing.available()) {
					send(chatId, "이 캐러셀을 인스타그램에 올릴까요? 누르면 바로 올라가요 (AI 표시 포함).",
							postButton(POST_CAROUSEL, "캐러셀 게시", v.id()));
				}
				else if (v.photos() > 0) {
					send(chatId, "AI로 만든 사진이 들어 있어요. 인스타그램에 올릴 때 AI 정보 라벨을 켜 주세요.", List.of());
				}
			}
			case SENT_KOREAN -> {
				var reel = latest(v.id(), "REEL");
				if (reel.isPresent() && !settled(reel)) {
					return;
				}
				if (reel.isPresent() && "READY".equals(reel.get().status())) {
					Path folder = workArea.folder("messenger-explainer-reel", v.id(), 1);
					reel.get().files().stream().map(f -> String.valueOf(f.get("name"))).filter(n -> n.endsWith(".mp4")).findFirst()
						.ifPresent(name -> chat.sendVideo(chatId, copy(reel.get().id(), name, folder), "릴스"));
					memory.explainerTold(v.id(), SENT_REEL_VIDEO);
					return;
				}
				send(chatId, "릴스는 만들지 못했어요. 웹 앱에서 다시 만들 수 있어요.", List.of());
				memory.explainerTold(v.id(), SENT_REEL);
			}
			case SENT_REEL_VIDEO -> {
				if (publishing.available()) {
					send(chatId, "이 릴스를 인스타그램에 올릴까요?", postButton(POST_REEL, "릴스 게시", v.id()));
				}
				memory.explainerTold(v.id(), SENT_REEL);
			}
			case SENT_REEL -> {
				String translation = explainers.translation(v.id()).status();
				if ("PENDING".equals(translation)) {
					return;
				}
				if (!"READY".equals(translation)) {
					send(chatId, "중국어판은 만들지 못했어요. 웹 앱에서 다시 번역할 수 있어요.", List.of());
					memory.explainerTold(v.id(), DELIVERED);
					return;
				}
				var chinese = latest(v.id(), "CAROUSEL_ZH");
				if (chinese.isEmpty()) {
					exports.requestExplainerExport(v.id(), "CAROUSEL_ZH");
					return;
				}
				if (!settled(chinese)) {
					return;
				}
				if ("READY".equals(chinese.get().status())) {
					List<Path> photos = pages(chinese.get(), "messenger-explainer-zh", v.id());
					if (!photos.isEmpty()) {
						chat.sendPhotos(chatId, photos, "샤오홍슈용 중국어판 " + photos.size() + "장");
					}
					memory.explainerTold(v.id(), SENT_ZH_ALBUM);
					return;
				}
				send(chatId, "중국어 캐러셀은 만들지 못했어요. 웹 앱에서 다시 만들 수 있어요.", List.of());
				memory.explainerTold(v.id(), DELIVERED);
			}
			case SENT_ZH_ALBUM -> {
				latest(v.id(), "CAROUSEL_ZH").filter(c -> "READY".equals(c.status()))
					.map(c -> pages(c, "messenger-explainer-zh", v.id())).filter(photos -> !photos.isEmpty())
					.ifPresent(photos -> chat.sendDocuments(chatId, photos, "중국어판 원본 사진"));
				memory.explainerTold(v.id(), SENT_ZH_FILES);
			}
			case SENT_ZH_FILES -> {
				latest(v.id(), "CAROUSEL_ZH").filter(c -> "READY".equals(c.status())).flatMap(this::caption)
					.ifPresent(text -> send(chatId, text, List.of()));
				memory.explainerTold(v.id(), DELIVERED);
			}
			default -> {
			}
		}
	}

	private List<Path> pages(ExportView export, String area, UUID explainerId) {
		Path folder = workArea.folder(area, explainerId, 1);
		List<Path> photos = new ArrayList<>();
		for (var file : export.files()) {
			String name = String.valueOf(file.get("name"));
			if (name.endsWith(".jpg")) {
				photos.add(copy(export.id(), name, folder));
			}
		}
		photos.sort(Comparator.comparing(Path::toString));
		return photos;
	}

	/** The post caption packed with the carousel, ready to paste. */
	private java.util.Optional<String> caption(ExportView export) {
		boolean packed = export.files().stream().anyMatch(f -> "caption.txt".equals(String.valueOf(f.get("name"))));
		if (!packed) {
			return java.util.Optional.empty();
		}
		try (InputStream in = exports.file(export.id(), "caption.txt").orElseThrow()) {
			return java.util.Optional.of(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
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
			throw new UncheckedIOException(e);
		}
	}

	private boolean owned(UUID explainerId, long chatId) {
		return memory.chatOfExplainer(explainerId).filter(c -> c == chatId).isPresent();
	}

	private void send(long chatId, String text, List<List<MessengerGateway.Button>> buttons) {
		MessengerGateway chat = gateway.getIfAvailable();
		if (chat != null) {
			chat.sendText(chatId, text, buttons);
		}
	}

}
