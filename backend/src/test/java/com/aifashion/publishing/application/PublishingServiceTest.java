package com.aifashion.publishing.application;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.explainer.api.Explainers;
import com.aifashion.export.api.ExportCommands;
import com.aifashion.export.api.ExportView;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.JobView;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.platform.DomainException;
import com.aifashion.publishing.api.PostView;
import com.aifashion.publishing.application.port.InstagramGateway;
import com.aifashion.publishing.application.port.PostRepository;
import com.aifashion.publishing.application.port.PublicStore;
import com.aifashion.publishing.application.port.PublishException;
import com.aifashion.publishing.config.PublishingProperties;
import com.aifashion.publishing.domain.Post;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** With a pretend store and a pretend Instagram: nothing here leaves the machine. */
class PublishingServiceTest {

	final UUID explainerId = UUID.randomUUID();
	final UUID carouselId = UUID.randomUUID();
	final UUID reelId = UUID.randomUUID();
	final MemoryPosts posts = new MemoryPosts();
	final FakeStore store = new FakeStore();
	final FakeInstagram instagram = new FakeInstagram();
	final ExportCommands exports = mock(ExportCommands.class);
	final Explainers explainers = mock(Explainers.class);
	final Jobs jobs = mock(Jobs.class);
	final List<UUID> enqueued = new ArrayList<>();
	PublishingService service = service(store, instagram);

	@SuppressWarnings("unchecked")
	PublishingService service(PublicStore s, InstagramGateway i) {
		ObjectProvider<PublicStore> stores = mock(ObjectProvider.class);
		when(stores.getIfAvailable()).thenReturn(s);
		ObjectProvider<InstagramGateway> gateways = mock(ObjectProvider.class);
		when(gateways.getIfAvailable()).thenReturn(i);
		var properties = new PublishingProperties(null,
				new PublishingProperties.Instagram("http://unused", "u", "t", Duration.ZERO, Duration.ofMinutes(5)));
		return new PublishingService(posts, exports, explainers, jobs, stores, gateways, properties,
				Clock.fixed(Instant.parse("2026-11-20T00:00:00Z"), ZoneOffset.UTC));
	}

	PublishingServiceTest() {
		ExplainerView approved = mock(ExplainerView.class);
		when(approved.status()).thenReturn("APPROVED");
		when(explainers.find(explainerId)).thenReturn(Optional.of(approved));
		var carousel = new ExportView(carouselId, "CAROUSEL", "READY", null,
				List.of(Map.of("name", "02.jpg"), Map.of("name", "01.jpg"), Map.of("name", "caption.txt"), Map.of("name", "carousel.zip")),
				Map.of(), null, Instant.EPOCH);
		var reel = new ExportView(reelId, "REEL", "READY", null, List.of(Map.of("name", "reel.mp4")), Map.of(), null, Instant.EPOCH);
		when(exports.explainerExports(explainerId)).thenReturn(List.of(reel, carousel));
		when(exports.file(any(), any())).thenAnswer(call -> Optional.of(new ByteArrayInputStream(
				"caption.txt".equals(call.getArgument(1)) ? "아메카지 코디 세 가지\n#아메카지".getBytes() : new byte[] { 1, 2, 3 })));
		when(jobs.enqueue(any())).thenAnswer(call -> {
			UUID id = UUID.randomUUID();
			enqueued.add(id);
			return job(id, JobStatus.QUEUED);
		});
	}

	static JobView job(UUID id, JobStatus status) {
		return new JobView(id, JobType.PUBLISH_INSTAGRAM, status, null, null, 0, 1, null, null, null, null, Instant.EPOCH, null);
	}

	JobOutcome run(PostView post) {
		JobOutcome outcome = service.publish(new JobContext(UUID.randomUUID(), JobType.PUBLISH_INSTAGRAM, 1, null,
				"instagram_post", post.id(), null));
		outcome.commit().run();
		return outcome;
	}

	@Test
	void aCarouselGoesUpInPageOrderWithItsCaptionAndTheFilesAreRemoved() {
		PostView post = service.request(explainerId, "CAROUSEL");
		assertThat(post.status()).isEqualTo("PENDING");

		assertThat(run(post)).isInstanceOf(JobOutcome.Succeeded.class);

		assertThat(instagram.calls).containsExactly("item ig/" + post.id() + "/01.jpg", "item ig/" + post.id() + "/02.jpg",
				"carousel [c1, c2] 아메카지 코디 세 가지\n#아메카지", "publish c3");
		assertThat(store.live).isEmpty();
		assertThat(store.deleted).hasSize(2);
		PostView done = service.posts(explainerId).getFirst();
		assertThat(done.status()).isEqualTo("PUBLISHED");
		assertThat(done.permalink()).isEqualTo("https://www.instagram.com/p/m-c3/");
		assertThat(service.unannounced()).extracting(PostView::id).containsExactly(post.id());
		service.announced(post.id());
		assertThat(service.unannounced()).isEmpty();
	}

	@Test
	void aReelWaitsUntilInstagramHasPreparedTheVideoAndUsesTheCarouselCaption() {
		instagram.inProgress = 2;
		PostView post = service.request(explainerId, "REEL");
		run(post);
		assertThat(instagram.calls).containsExactly("reel ig/" + post.id() + "/reel.mp4 아메카지 코디 세 가지\n#아메카지", "publish c1");
		assertThat(instagram.statusChecks).isEqualTo(3);
		assertThat(service.posts(explainerId).getFirst().status()).isEqualTo("PUBLISHED");
	}

	@Test
	void askingTwiceIsOnePost() {
		PostView first = service.request(explainerId, "CAROUSEL");
		when(jobs.find(enqueued.getFirst())).thenReturn(Optional.of(job(enqueued.getFirst(), JobStatus.RUNNING)));
		assertThat(service.request(explainerId, "CAROUSEL").id()).isEqualTo(first.id());
		assertThat(enqueued).hasSize(1);
		run(first);
		assertThat(service.request(explainerId, "CAROUSEL").status()).isEqualTo("PUBLISHED");
		assertThat(posts.rows).hasSize(1);
		assertThat(instagram.calls.stream().filter(c -> c.startsWith("publish"))).hasSize(1);
	}

	@Test
	void aRunCutOffAfterPublishingDoesNotPublishAgain() {
		PostView post = service.request(explainerId, "CAROUSEL");
		posts.save(posts.find(post.id()).orElseThrow().withContainer("c9", Instant.EPOCH));
		instagram.status.put("c9", InstagramGateway.ContainerStatus.PUBLISHED);
		// the job that ran is gone: asking again picks the post up instead of making a second one
		when(jobs.find(enqueued.getFirst())).thenReturn(Optional.of(job(enqueued.getFirst(), JobStatus.FAILED)));
		assertThat(service.request(explainerId, "CAROUSEL").id()).isEqualTo(post.id());
		assertThat(enqueued).hasSize(2);

		run(post);

		assertThat(instagram.calls).isEmpty();
		assertThat(service.posts(explainerId).getFirst().status()).isEqualTo("PUBLISHED");
	}

	@Test
	void aRunCutOffBeforePublishingPublishesTheContainerItAlreadyHas() {
		PostView post = service.request(explainerId, "CAROUSEL");
		posts.save(posts.find(post.id()).orElseThrow().withContainer("c9", Instant.EPOCH));
		instagram.status.put("c9", InstagramGateway.ContainerStatus.FINISHED);
		run(post);
		assertThat(instagram.calls).containsExactly("publish c9");
	}

	@Test
	void aFailureIsRecordedTheFilesAreRemovedAndAnotherTryIsANewPost() {
		instagram.failPublish = new PublishException("INSTAGRAM_190", "media_publish: token expired", false);
		PostView post = service.request(explainerId, "CAROUSEL");
		assertThat(run(post)).isInstanceOf(JobOutcome.Failed.class);
		PostView failed = service.posts(explainerId).getFirst();
		assertThat(failed.status()).isEqualTo("FAILED");
		assertThat(failed.failure()).isEqualTo("INSTAGRAM_190: media_publish: token expired");
		assertThat(store.live).isEmpty();

		instagram.failPublish = null;
		PostView again = service.request(explainerId, "CAROUSEL");
		assertThat(again.id()).isNotEqualTo(post.id());
	}

	@Test
	void aPublishWhoseAnswerWasLostButWentUpIsPublishedNotFailed() {
		instagram.failPublish = new PublishException("INSTAGRAM_NETWORK", "media_publish: network error", true);
		instagram.publishedAnyway = true;
		PostView post = service.request(explainerId, "CAROUSEL");
		assertThat(run(post)).isInstanceOf(JobOutcome.Succeeded.class);
		assertThat(service.posts(explainerId).getFirst().status()).isEqualTo("PUBLISHED");
		assertThat(service.request(explainerId, "CAROUSEL").id()).isEqualTo(post.id());
		assertThat(posts.rows).hasSize(1);
	}

	@Test
	void aPublishWhoseAnswerWasLostAndDidNotGoUpFailsAndMayBeAskedAgain() {
		instagram.failPublish = new PublishException("INSTAGRAM_NETWORK", "media_publish: network error", true);
		PostView post = service.request(explainerId, "CAROUSEL");
		run(post);
		// not up when asked, but a call that got no answer may still go through: recorded as not confirmed
		assertThat(service.posts(explainerId).getFirst().failure()).startsWith("INSTAGRAM_UNCONFIRMED");
		instagram.failPublish = null;
		// still not up at the next request: a new post may be made
		assertThat(service.request(explainerId, "CAROUSEL").id()).isNotEqualTo(post.id());
	}

	@Test
	void aPublishThatTimedOutAndWentUpLateIsNotPostedASecondTime() {
		instagram.failPublish = new PublishException("INSTAGRAM_NETWORK", "media_publish: timed out", true);
		PostView post = service.request(explainerId, "CAROUSEL");
		run(post);
		String container = posts.find(post.id()).orElseThrow().containerId();

		// Instagram put it up after the checks had given up
		instagram.status.put(container, InstagramGateway.ContainerStatus.PUBLISHED);
		instagram.failPublish = null;
		PostView settled = service.request(explainerId, "CAROUSEL");
		assertThat(settled.id()).isEqualTo(post.id());
		assertThat(settled.status()).isEqualTo("PUBLISHED");
		assertThat(posts.rows).hasSize(1);
		assertThat(enqueued).hasSize(1);
	}

	@Test
	void aRunPickedUpAgainThatCannotAskAboutItsContainerIsNotAnOrdinaryFailure() {
		PostView post = service.request(explainerId, "CAROUSEL");
		posts.save(posts.find(post.id()).orElseThrow().withContainer("c9", Instant.EPOCH));
		instagram.publishTried = true;
		instagram.failStatusAfterPublish = true;

		assertThat(run(post)).isInstanceOf(JobOutcome.Failed.class);

		assertThat(instagram.calls).isEmpty();
		assertThat(service.posts(explainerId).getFirst().failure()).startsWith("INSTAGRAM_UNCONFIRMED");
		assertThatThrownBy(() -> service.request(explainerId, "CAROUSEL"))
			.isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo("POST_UNCONFIRMED"));
		assertThat(posts.rows).hasSize(1);
	}

	@Test
	void aPublishThatCannotBeConfirmedIsSettledBeforeASecondPostIsMade() {
		instagram.failPublish = new PublishException("INSTAGRAM_NETWORK", "media_publish: network error", true);
		instagram.failStatusAfterPublish = true;
		PostView post = service.request(explainerId, "CAROUSEL");
		run(post);
		assertThat(service.posts(explainerId).getFirst().failure()).startsWith("INSTAGRAM_UNCONFIRMED");

		// still no answer: no second post
		assertThatThrownBy(() -> service.request(explainerId, "CAROUSEL"))
			.isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo("POST_UNCONFIRMED"));
		assertThat(posts.rows).hasSize(1);

		// it had gone up after all
		instagram.failStatusAfterPublish = false;
		instagram.status.put("c3", InstagramGateway.ContainerStatus.PUBLISHED);
		PostView settled = service.request(explainerId, "CAROUSEL");
		assertThat(settled.id()).isEqualTo(post.id());
		assertThat(settled.status()).isEqualTo("PUBLISHED");
		assertThat(posts.rows).hasSize(1);
		assertThat(enqueued).hasSize(1);
	}

	@Test
	void aContainerInstagramCannotPrepareIsAFailureWithoutPublishing() {
		instagram.error = true;
		run(service.request(explainerId, "REEL"));
		assertThat(instagram.calls).noneMatch(c -> c.startsWith("publish"));
		assertThat(service.posts(explainerId).getFirst().failure()).startsWith("INSTAGRAM_CONTAINER_ERROR");
	}

	@Test
	void nothingIsPostedWithoutConfigurationApprovalOrFiles() {
		assertThatThrownBy(() -> service(null, instagram).request(explainerId, "CAROUSEL"))
			.isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo("PUBLISHING_NOT_CONFIGURED"));
		assertThatThrownBy(() -> service.request(explainerId, "STORY"))
			.isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo("POST_KIND"));
		when(exports.explainerExports(explainerId)).thenReturn(List.of());
		assertThatThrownBy(() -> service.request(explainerId, "REEL"))
			.isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo("EXPORT_NOT_READY"));
		ExplainerView review = mock(ExplainerView.class);
		when(review.status()).thenReturn("REVIEW");
		when(explainers.find(explainerId)).thenReturn(Optional.of(review));
		assertThatThrownBy(() -> service.request(explainerId, "REEL"))
			.isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo("EXPLAINER_NOT_APPROVED"));
		assertThat(posts.rows).isEmpty();
	}

	static class FakeStore implements PublicStore {
		final List<String> live = new ArrayList<>();
		final List<String> deleted = new ArrayList<>();

		@Override
		public URI put(String key, byte[] bytes, String contentType) {
			live.add(key);
			return URI.create("https://files.example/" + key);
		}

		@Override
		public void delete(String key) {
			live.remove(key);
			deleted.add(key);
		}
	}

	static class FakeInstagram implements InstagramGateway {
		final List<String> calls = new ArrayList<>();
		final Map<String, ContainerStatus> status = new HashMap<>();
		int containers;
		int inProgress;
		int statusChecks;
		boolean error;
		PublishException failPublish;
		boolean publishedAnyway;
		boolean failStatusAfterPublish;
		boolean publishTried;

		@Override
		public RefreshedToken refreshToken() {
			throw new UnsupportedOperationException();
		}

		private String next() {
			return "c" + ++containers;
		}

		private static String key(URI uri) {
			return uri.getPath().substring(1);
		}

		@Override
		public String carouselItem(URI image) {
			calls.add("item " + key(image));
			return next();
		}

		@Override
		public String carousel(List<String> items, String caption) {
			calls.add("carousel " + items + " " + caption);
			return next();
		}

		@Override
		public String reel(URI video, String caption) {
			calls.add("reel " + key(video) + " " + caption);
			return next();
		}

		@Override
		public ContainerStatus status(String containerId) {
			statusChecks++;
			if (publishTried && failStatusAfterPublish) {
				throw new PublishException("INSTAGRAM_NETWORK", "status: network error", true);
			}
			if (status.containsKey(containerId)) {
				return status.get(containerId);
			}
			if (error) {
				return ContainerStatus.ERROR;
			}
			return inProgress-- > 0 ? ContainerStatus.IN_PROGRESS : ContainerStatus.FINISHED;
		}

		@Override
		public String publish(String containerId) {
			publishTried = true;
			if (failPublish != null) {
				if (publishedAnyway) {
					status.put(containerId, ContainerStatus.PUBLISHED);
				}
				throw failPublish;
			}
			calls.add("publish " + containerId);
			return "m-" + containerId;
		}

		@Override
		public Optional<String> permalink(String mediaId) {
			return Optional.of("https://www.instagram.com/p/" + mediaId + "/");
		}
	}

	/** Keeps the one-live-post rule the way the database index does. */
	static class MemoryPosts implements PostRepository {
		final Map<UUID, Post> rows = new java.util.LinkedHashMap<>();
		final Map<UUID, UUID> jobs = new HashMap<>();
		final List<UUID> told = new ArrayList<>();

		@Override
		public void insert(Post post, UUID jobId) {
			if (rows.values().stream().anyMatch(p -> p.live() && p.explainerId().equals(post.explainerId()) && p.kind() == post.kind())) {
				throw new IllegalStateException("instagram_posts_one_live");
			}
			rows.put(post.id(), post);
		}

		@Override
		public void save(Post post) {
			rows.put(post.id(), post);
		}

		@Override
		public void job(UUID postId, UUID jobId) {
			jobs.put(postId, jobId);
		}

		@Override
		public Optional<Post> find(UUID id) {
			return Optional.ofNullable(rows.get(id));
		}

		@Override
		public Optional<UUID> jobOf(UUID postId) {
			return Optional.ofNullable(jobs.get(postId));
		}

		@Override
		public List<Post> ofExplainer(UUID explainerId) {
			return rows.values().stream().filter(p -> p.explainerId().equals(explainerId)).toList().reversed();
		}

		@Override
		public List<Post> unannounced() {
			return rows.values().stream().filter(p -> p.status() != Post.Status.PENDING && !told.contains(p.id())).toList();
		}

		@Override
		public void announced(UUID postId) {
			told.add(postId);
		}
	}

}
