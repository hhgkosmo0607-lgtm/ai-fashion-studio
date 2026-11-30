package com.aifashion.messenger.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.explainer.api.Explainers;
import com.aifashion.explainer.api.ManuscriptView;
import com.aifashion.messenger.application.port.ChatMemory;
import com.aifashion.messenger.application.port.TopicPool;
import com.aifashion.messenger.application.port.TopicPool.Lane;
import com.aifashion.platform.DomainException;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Pieces made on request: topic from the request or the pool (lanes in turn), then review by rule. */
class AutoMakerTest {

	final Explainers explainers = mock(Explainers.class);
	final ChatMemory memory = mock(ChatMemory.class);
	final Pool pool = new Pool();
	final UUID pieceId = UUID.randomUUID();
	final AutoMaker track;

	AutoMakerTest() {
		when(explainers.create(anyString(), any(), eq(AutoMaker.PHOTOS))).thenReturn(view("DRAFT", List.of(), Map.of(), List.of()));
		track = new AutoMaker(pool, explainers, memory, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
	}

	ExplainerView view(String status, List<String> pending, Map<String, ExplainerView.FindingView> findings,
			List<ExplainerView.ImageView> images) {
		var none = new ManuscriptView.Diagram("NONE", null, List.of(), List.of(), List.of());
		var manuscript = new ManuscriptView("주제", "제목", "Title", List.of(
				new ManuscriptView.Slide("s01", 1, "COVER", "표지", List.of(), none),
				new ManuscriptView.Slide("s02", 2, "DEFINITION", "정의",
						List.of(new ManuscriptView.Sentence("s02-1", "첫 줄", "FACT"), new ManuscriptView.Sentence("s02-2", "둘째 줄", "FACT")), none),
				new ManuscriptView.Slide("s03", 3, "MYTH", "오해",
						List.of(new ManuscriptView.Sentence("s03-1", "오해 문장", "FACT"), new ManuscriptView.Sentence("s03-2", "사실 문장", "FACT")), none)));
		return new ExplainerView(pieceId, status, "주제", null, manuscript, findings, Map.of(), pending, false, null, 0, Instant.EPOCH,
				14, images);
	}

	@Test
	void takesTheNextLaneFromThePoolOrTheTopicOfTheRequest() {
		pool.add(Lane.OUTFIT, "코디 주제");
		pool.add(Lane.HISTORY, "역사 주제");
		assertThat(track.start("", 7L)).contains(new AutoMaker.Started(pieceId, "코디 주제"));
		verify(explainers).create("코디 주제", null, AutoMaker.PHOTOS);
		verify(explainers).requestWriting(pieceId);
		verify(memory).rememberExplainer(pieceId, 7L);
		assertThat(track.owns(pieceId)).isTrue();
		assertThat(pool.topics().getFirst().usedOn()).isNotNull();

		// the next request takes the next lane; several a day are fine
		assertThat(track.start(null, 7L)).isPresent();
		verify(explainers).create("역사 주제", null, AutoMaker.PHOTOS);

		// a topic given with the request does not touch the pool
		assertThat(track.start(" 로퍼의 종류 ", null)).contains(new AutoMaker.Started(pieceId, "로퍼의 종류"));
		verify(explainers).create("로퍼의 종류", null, AutoMaker.PHOTOS);
	}

	/** A "/post" delivered again after a restart, or a second tap, must not write the same piece twice. */
	@Test
	void oneAutomaticPieceIsWrittenAtATime() {
		assertThat(track.start("첫 주제", 7L)).isPresent();
		when(explainers.find(pieceId)).thenReturn(java.util.Optional.of(view("WRITING", List.of(), Map.of(), List.of())));
		assertThatThrownBy(() -> track.start("둘째 주제", 7L)).isInstanceOf(DomainException.class).hasMessageContaining("still being written");
		verify(explainers, never()).create(eq("둘째 주제"), any(), anyInt());
		when(explainers.find(pieceId)).thenReturn(java.util.Optional.of(view("REVIEW", List.of(), Map.of(), List.of())));
		assertThat(track.start("둘째 주제", 7L)).isPresent();
	}

	@Test
	void emptyPoolWithoutATopicStartsNothing() {
		assertThat(track.start("", 7L)).isEmpty();
		verify(explainers, never()).create(anyString(), any(), eq(AutoMaker.PHOTOS));
	}

	@Test
	void reviewAppliesTheRulesThenUsesPhotosAndApproves() {
		var findings = Map.of("s02-1", new ExplainerView.FindingView("CHECK", "조건 필요", "조건을 붙인 첫 줄"),
				"s02-2", new ExplainerView.FindingView("CHECK", "근거 부족", null),
				"s03-1", new ExplainerView.FindingView("WRONG", "오해 문장", null));
		UUID imageId = UUID.randomUUID();
		UUID badId = UUID.randomUUID();
		var images = List.of(new ExplainerView.ImageView("s02", imageId, "READY", 1, null, "PASS", null),
				new ExplainerView.ImageView("s04", badId, "READY", 1, null, "FAIL", "손가락이 여섯 개예요"));
		var piece = view("REVIEW", List.of("s02-1", "s02-2", "s03-1"), findings, images);
		when(explainers.find(pieceId)).thenReturn(Optional.of(piece));

		var review = track.review(piece);

		assertThat(review.outcome()).isEqualTo(AutoMaker.Outcome.APPROVED);
		ArgumentCaptor<ManuscriptView> edited = ArgumentCaptor.forClass(ManuscriptView.class);
		verify(explainers).edit(eq(pieceId), edited.capture());
		assertThat(edited.getValue().slides().get(1).sentences().getFirst().text()).isEqualTo("조건을 붙인 첫 줄");
		verify(explainers).decide(pieceId, "s02-1", "EDIT");
		verify(explainers).decide(pieceId, "s02-2", "DELETE");
		verify(explainers).decide(pieceId, "s03-1", "KEEP_CONFIRMED");
		verify(explainers).acceptImage(pieceId, imageId);
		// a photo the check failed is taken out, never used
		verify(explainers).removePhotoSlide(pieceId, "s04");
		verify(explainers, never()).acceptImage(pieceId, badId);
		assertThat(review.note()).contains("품질 검사로 뺀 사진 1장");
		verify(explainers).approve(pieceId, true);
	}

	/** A piece the rules stopped at still has unchosen photos; "이대로 완성" in the chat must be able to end it. */
	@Test
	void finishingByHandUsesThePhotosThatAreThere() {
		UUID good = UUID.randomUUID();
		var images = List.of(new ExplainerView.ImageView("s02", good, "READY", 1, null, "PASS", null),
				new ExplainerView.ImageView("s04", UUID.randomUUID(), "FAILED", 3, "거절"));
		when(explainers.find(pieceId)).thenReturn(Optional.of(view("REVIEW", List.of(), Map.of(), images)));

		track.finish(pieceId);

		verify(explainers).acceptImage(pieceId, good);
		verify(explainers).removePhotoSlide(pieceId, "s04");
		verify(explainers).approve(pieceId, true);
	}

	@Test
	void finishingByHandWaitsForPhotosStillBeingMade() {
		var images = List.of(new ExplainerView.ImageView("s02", UUID.randomUUID(), "GENERATING", 1, null));
		when(explainers.find(pieceId)).thenReturn(Optional.of(view("REVIEW", List.of(), Map.of(), images)));

		org.assertj.core.api.Assertions.assertThatThrownBy(() -> track.finish(pieceId))
			.isInstanceOfSatisfying(com.aifashion.platform.DomainException.class, e -> assertThat(e.code()).isEqualTo("PHOTOS_NOT_READY"));
		verify(explainers, never()).approve(any(), eq(true));
	}

	/** Started with the button in the web app: no chat follows it, so it is settled on the clock. */
	@Test
	void aPieceNoChatAskedForIsSettledAndItsCarouselMade() {
		var exports = mock(com.aifashion.export.api.ExportCommands.class);
		var unattended = new UnattendedPieces(track, pool, memory, explainers, exports);
		track.start("로퍼의 종류", null);
		when(memory.chatOfExplainer(pieceId)).thenReturn(Optional.empty());
		when(explainers.find(pieceId)).thenReturn(Optional.of(view("WRITING", List.of(), Map.of(), List.of())));
		unattended.tick();
		verify(explainers, never()).approve(any(), eq(true));

		when(explainers.find(pieceId)).thenReturn(Optional.of(view("REVIEW", List.of(), Map.of(), List.of())));
		unattended.tick();
		verify(explainers).approve(pieceId, true);
		verify(exports).composeExplainer(pieceId);
		verify(exports).requestExplainerExport(pieceId, "CAROUSEL");
		verify(exports).requestExplainerExport(pieceId, "REEL");
	}

	@Test
	void aPieceAChatAskedForIsLeftToThatChatAndAStoppedOneIsLookedAtOnce() {
		var exports = mock(com.aifashion.export.api.ExportCommands.class);
		var unattended = new UnattendedPieces(track, pool, memory, explainers, exports);
		track.start("로퍼의 종류", 7L);
		var wrong = Map.of("s02-1", new ExplainerView.FindingView("WRONG", "사실과 다름", "고친 문장"));
		when(explainers.find(pieceId)).thenReturn(Optional.of(view("REVIEW", List.of("s02-1"), wrong, List.of())));
		when(memory.chatOfExplainer(pieceId)).thenReturn(Optional.of(7L));
		unattended.tick();
		verify(explainers, never()).find(pieceId);

		when(memory.chatOfExplainer(pieceId)).thenReturn(Optional.empty());
		unattended.tick();
		unattended.tick();
		verify(explainers, org.mockito.Mockito.times(1)).find(pieceId);
		verify(explainers, never()).approve(any(), eq(true));
	}

	@Test
	void reviewWaitsForPhotosAndStopsOnAWrongLine() {
		var generating = List.of(new ExplainerView.ImageView("s02", UUID.randomUUID(), "GENERATING", 1, null));
		assertThat(track.review(view("REVIEW", List.of(), Map.of(), generating)).outcome()).isEqualTo(AutoMaker.Outcome.WAITING);

		// a photo nobody has looked at is sent to the check first; nothing is approved meanwhile
		var unchecked = List.of(new ExplainerView.ImageView("s02", UUID.randomUUID(), "READY", 1, null));
		assertThat(track.review(view("REVIEW", List.of(), Map.of(), unchecked)).outcome()).isEqualTo(AutoMaker.Outcome.WAITING);
		verify(explainers).requestPhotoCheck(pieceId);

		var wrong = Map.of("s02-1", new ExplainerView.FindingView("WRONG", "사실과 다름", "고친 문장"));
		assertThat(track.review(view("REVIEW", List.of("s02-1"), wrong, List.of())).outcome()).isEqualTo(AutoMaker.Outcome.STOPPED);
		verify(explainers, never()).approve(any(), eq(true));
	}

	/** The pool in memory. */
	static class Pool implements TopicPool {

		final List<Topic> topics = new ArrayList<>();
		final List<Piece> pieces = new ArrayList<>();

		@Override
		public List<Topic> topics() {
			return List.copyOf(topics);
		}

		@Override
		public Topic add(Lane lane, String topic) {
			var created = new Topic(UUID.randomUUID(), lane, topic, null, null);
			topics.add(created);
			return created;
		}

		@Override
		public void remove(UUID topicId) {
			topics.removeIf(t -> t.id().equals(topicId) && t.usedOn() == null);
		}

		@Override
		public Optional<Topic> next(Lane lane) {
			return topics.stream().filter(t -> t.lane() == lane && t.usedOn() == null).findFirst();
		}

		@Override
		public void markUsed(UUID topicId, LocalDate date, UUID explainerId) {
			topics.replaceAll(t -> t.id().equals(topicId) ? new Topic(t.id(), t.lane(), t.topic(), date, explainerId) : t);
		}

		@Override
		public void remember(UUID explainerId, Lane lane) {
			pieces.add(new Piece(explainerId, lane, Instant.EPOCH));
		}

		@Override
		public List<Piece> recent(int limit) {
			return pieces.reversed().stream().limit(limit).toList();
		}

		@Override
		public boolean automatic(UUID explainerId) {
			return pieces.stream().anyMatch(p -> explainerId.equals(p.explainerId()));
		}
	}
}
