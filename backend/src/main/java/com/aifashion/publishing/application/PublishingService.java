package com.aifashion.publishing.application;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.aifashion.explainer.api.Explainers;
import com.aifashion.export.api.ExportCommands;
import com.aifashion.export.api.ExportView;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.id.Ids;
import com.aifashion.publishing.api.PostView;
import com.aifashion.publishing.api.Publishing;
import com.aifashion.publishing.application.port.InstagramGateway;
import com.aifashion.publishing.application.port.InstagramGateway.ContainerStatus;
import com.aifashion.publishing.application.port.PostRepository;
import com.aifashion.publishing.application.port.PublicStore;
import com.aifashion.publishing.application.port.PublishException;
import com.aifashion.publishing.config.PublishingProperties;
import com.aifashion.publishing.domain.Post;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Puts a finished piece on Instagram when a person asks: the rendered files go to the public store, Instagram
 * fetches them into a container, the container is published, and the files are removed again.
 *
 * <p>Not posting twice matters more than posting at all. The database allows one live post per piece and kind, the
 * job runs once, and the container id is saved before publishing so a run that was cut off asks Instagram what became
 * of the container instead of publishing again.
 */
@Service
public class PublishingService implements Publishing {

	private static final Logger log = LoggerFactory.getLogger(PublishingService.class);

	/** Failure code of a post that may or may not be up. */
	static final String UNCONFIRMED = "INSTAGRAM_UNCONFIRMED";
	private static final int CONFIRM_CHECKS = 3;

	private final PostRepository posts;
	private final ExportCommands exports;
	private final Explainers explainers;
	private final Jobs jobs;
	private final ObjectProvider<PublicStore> store;
	private final ObjectProvider<InstagramGateway> instagram;
	private final PublishingProperties properties;
	private final Clock clock;

	PublishingService(PostRepository posts, ExportCommands exports, Explainers explainers, Jobs jobs,
			ObjectProvider<PublicStore> store, ObjectProvider<InstagramGateway> instagram, PublishingProperties properties,
			Clock clock) {
		this.posts = posts;
		this.exports = exports;
		this.explainers = explainers;
		this.jobs = jobs;
		this.store = store;
		this.instagram = instagram;
		this.properties = properties;
		this.clock = clock;
	}

	@Override
	public boolean available() {
		return store.getIfAvailable() != null && instagram.getIfAvailable() != null;
	}

	@Override
	@Transactional
	public PostView request(UUID explainerId, String kindName) {
		if (!available()) {
			throw new DomainException("PUBLISHING_NOT_CONFIGURED", "Instagram or the public store is not configured");
		}
		Post.Kind kind;
		try {
			kind = Post.Kind.valueOf(kindName);
		}
		catch (IllegalArgumentException | NullPointerException e) {
			throw new DomainException("POST_KIND", "kind is CAROUSEL or REEL");
		}
		var live = posts.ofExplainer(explainerId).stream().filter(p -> p.kind() == kind && p.live()).findFirst();
		if (live.isPresent()) {
			Post post = live.get();
			// a run that died (the app was stopped) leaves a pending post without an active job: pick it up again
			boolean abandoned = post.status() == Post.Status.PENDING
					&& posts.jobOf(post.id()).flatMap(jobs::find).map(j -> !j.status().isActive()).orElse(true);
			if (abandoned) {
				posts.job(post.id(), enqueue(post.id()));
			}
			return view(post);
		}
		var settled = settleUnconfirmed(explainerId, kind);
		if (settled.isPresent()) {
			return view(settled.get());
		}
		var explainer = explainers.find(explainerId).orElseThrow(() -> new NotFoundException("explainer", explainerId));
		if (!"APPROVED".equals(explainer.status())) {
			throw new DomainException("EXPLAINER_NOT_APPROVED", "approve the manuscript first");
		}
		ExportView export = exports.explainerExports(explainerId).stream().filter(e -> kind.name().equals(e.kind())).findFirst()
			.filter(e -> "READY".equals(e.status()))
			.orElseThrow(() -> new DomainException("EXPORT_NOT_READY", "make the " + kind.name().toLowerCase() + " first"));
		Post post = Post.request(Ids.newId(clock), explainerId, kind, export.id(), clock.instant());
		posts.insert(post, null);
		posts.job(post.id(), enqueue(post.id()));
		return view(post);
	}

	@Override
	public List<PostView> posts(UUID explainerId) {
		return posts.ofExplainer(explainerId).stream().map(PublishingService::view).toList();
	}

	@Override
	public List<PostView> unannounced() {
		return posts.unannounced().stream().map(PublishingService::view).toList();
	}

	@Override
	public void announced(UUID postId) {
		posts.announced(postId);
	}

	private UUID enqueue(UUID postId) {
		return jobs.enqueue(new JobRequest(JobType.PUBLISH_INSTAGRAM, "PUBLISH_INSTAGRAM:" + postId + ":" + clock.millis(),
				null, "instagram_post", postId, null, 10, false, null)).id();
	}

	JobOutcome publish(JobContext context) {
		Post post = posts.find(context.targetId()).orElse(null);
		PublicStore files = store.getIfAvailable();
		InstagramGateway gateway = instagram.getIfAvailable();
		if (post == null || post.status() != Post.Status.PENDING) {
			return JobOutcome.succeeded();
		}
		if (files == null || gateway == null) {
			return failed(post, new PublishException("PUBLISHING_NOT_CONFIGURED", "Instagram or the public store is not configured", false));
		}
		List<String> keys = new ArrayList<>();
		try {
			String container = post.containerId();
			if (container != null) {
				ContainerStatus before;
				try {
					before = gateway.status(container);
				}
				catch (PublishException e) {
					// an earlier run may have published this container; without an answer nobody knows, and an
					// ordinary failure here would let the next request post a second time
					return failed(post, new PublishException(UNCONFIRMED,
							"could not confirm whether the earlier try went up (" + e.code() + ")", true));
				}
				if (before == ContainerStatus.PUBLISHED) {
					// the earlier run did publish and was cut off before it could write that down
					Post done = post.published(null, null, clock.instant());
					return JobOutcome.succeeded().withCommit(() -> posts.save(done));
				}
				if (before != ContainerStatus.FINISHED) {
					container = null;
				}
			}
			if (container == null) {
				container = container(post, files, gateway, keys);
				awaitReady(gateway, container);
				post = post.withContainer(container, clock.instant());
				posts.save(post);
			}
			String mediaId;
			try {
				mediaId = gateway.publish(container);
			}
			catch (PublishException e) {
				return afterFailedPublish(post, gateway, container, e);
			}
			Post done = post.published(mediaId, gateway.permalink(mediaId).orElse(null), clock.instant());
			return JobOutcome.succeeded().withCommit(() -> posts.save(done));
		}
		catch (PublishException e) {
			return failed(post, e);
		}
		finally {
			for (String key : keys) {
				try {
					files.delete(key);
				}
				catch (PublishException e) {
					// the bucket's own one-day rule removes what is left
					log.warn("could not remove a published file from the public store: {}", e.code());
				}
			}
		}
	}

	/**
	 * A publish call that ends in an error may still have gone through (the answer was lost, or it timed out), so the
	 * container is asked before anything is written down. When even that cannot be answered the failure is marked
	 * {@link #UNCONFIRMED}, and the next request settles it before a second post is made.
	 */
	private JobOutcome afterFailedPublish(Post post, InstagramGateway gateway, String container, PublishException e) {
		ContainerStatus after = null;
		for (int check = 0; check < CONFIRM_CHECKS; check++) {
			try {
				after = gateway.status(container);
			}
			catch (PublishException unknown) {
				after = null;
			}
			// a refusal Instagram answered itself is final; a lost answer gets a little time to show up
			if (after == ContainerStatus.PUBLISHED || (!e.retryable() && after != null) || check == CONFIRM_CHECKS - 1) {
				break;
			}
			try {
				Thread.sleep(properties.instagram().pollInterval());
			}
			catch (InterruptedException interrupted) {
				Thread.currentThread().interrupt();
				after = null;
				break;
			}
		}
		if (after == ContainerStatus.PUBLISHED) {
			Post done = post.published(null, null, clock.instant());
			return JobOutcome.succeeded().withCommit(() -> posts.save(done));
		}
		if (after == null || e.retryable()) {
			// no answer at all, or the publish call itself got no answer and the post is not up yet: Instagram may
			// still put it up late, so the next request looks once more before making another
			return failed(post, new PublishException(UNCONFIRMED, "could not confirm whether the post went up (" + e.code() + ")", true));
		}
		return failed(post, e);
	}

	/**
	 * Before a new post replaces one whose outcome was never confirmed: if that one did go up, it is the post.
	 *
	 * @return the earlier post, now published, or empty when a new one may be made
	 */
	private java.util.Optional<Post> settleUnconfirmed(UUID explainerId, Post.Kind kind) {
		Post last = posts.ofExplainer(explainerId).stream().filter(p -> p.kind() == kind).findFirst().orElse(null);
		if (last == null || last.status() != Post.Status.FAILED || last.containerId() == null || last.failure() == null
				|| !last.failure().startsWith(UNCONFIRMED)) {
			return java.util.Optional.empty();
		}
		ContainerStatus now;
		try {
			now = instagram.getIfAvailable().status(last.containerId());
		}
		catch (PublishException e) {
			throw new DomainException("POST_UNCONFIRMED", "cannot tell yet whether the last try went up; try again later");
		}
		if (now != ContainerStatus.PUBLISHED) {
			return java.util.Optional.empty();
		}
		Post done = last.published(null, null, clock.instant());
		posts.save(done);
		return java.util.Optional.of(done);
	}

	private String container(Post post, PublicStore files, InstagramGateway gateway, List<String> keys) {
		ExportView export = exports.explainerExports(post.explainerId()).stream().filter(e -> e.id().equals(post.exportId()))
			.findFirst().orElseThrow(() -> new PublishException("EXPORT_GONE", "the rendered files are gone", false));
		List<String> names = export.files().stream().map(f -> String.valueOf(f.get("name"))).sorted().toList();
		List<String> images = names.stream().filter(n -> n.endsWith(".jpg")).toList();
		List<String> videos = names.stream().filter(n -> n.endsWith(".mp4")).toList();
		String caption = caption(post, names);
		String problem = Post.problem(post.kind(), images.size(), videos.size(), caption);
		if (problem != null) {
			throw new PublishException("POST_SHAPE", problem, false);
		}
		if (post.kind() == Post.Kind.REEL) {
			return gateway.reel(upload(post, export.id(), videos.getFirst(), "video/mp4", files, keys), caption);
		}
		List<String> items = new ArrayList<>();
		for (String image : images) {
			items.add(gateway.carouselItem(upload(post, export.id(), image, "image/jpeg", files, keys)));
		}
		return gateway.carousel(items, caption);
	}

	/** The caption is written with the carousel; the reel of the same piece uses it too. */
	private String caption(Post post, List<String> names) {
		UUID exportId = names.contains("caption.txt") ? post.exportId()
				: exports.explainerExports(post.explainerId()).stream()
					.filter(e -> "CAROUSEL".equals(e.kind()) && "READY".equals(e.status())
							&& e.files().stream().anyMatch(f -> "caption.txt".equals(String.valueOf(f.get("name")))))
					.map(ExportView::id).findFirst().orElse(null);
		return exportId == null ? null : new String(bytes(exportId, "caption.txt"), StandardCharsets.UTF_8).strip();
	}

	private URI upload(Post post, UUID exportId, String name, String contentType, PublicStore files, List<String> keys) {
		// the post id is random, so the address cannot be guessed while the file is up
		String key = "ig/" + post.id() + "/" + name;
		keys.add(key);
		return files.put(key, bytes(exportId, name), contentType);
	}

	private byte[] bytes(UUID exportId, String name) {
		try (InputStream in = exports.file(exportId, name)
			.orElseThrow(() -> new PublishException("EXPORT_GONE", "a rendered file is gone", false))) {
			return in.readAllBytes();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Instagram fetches and converts the media on its side; a video takes a while. */
	private void awaitReady(InstagramGateway gateway, String container) {
		Duration waited = Duration.ZERO;
		while (true) {
			ContainerStatus status = gateway.status(container);
			if (status == ContainerStatus.FINISHED) {
				return;
			}
			if (status != ContainerStatus.IN_PROGRESS) {
				throw new PublishException("INSTAGRAM_CONTAINER_" + status, "Instagram could not prepare the media (" + status + ")", false);
			}
			if (waited.compareTo(properties.instagram().pollLimit()) >= 0) {
				throw new PublishException("INSTAGRAM_CONTAINER_TIMEOUT", "Instagram did not finish preparing the media in time", false);
			}
			try {
				Thread.sleep(properties.instagram().pollInterval());
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new PublishException("INSTAGRAM_INTERRUPTED", "interrupted while waiting for Instagram", true);
			}
			waited = waited.plus(properties.instagram().pollInterval());
		}
	}

	/**
	 * The posting job ended without saying how it went (the app was stopped, an unexpected error). A post that already
	 * had its container may have gone up, so it is recorded as unconfirmed and looked up before another is made; either
	 * way the post stops being pending and the user is told.
	 */
	void giveUp(JobContext context, String code) {
		posts.find(context.targetId()).filter(p -> p.status() == Post.Status.PENDING).ifPresent(p -> posts.save(p.failed(
				(p.containerId() == null ? code : UNCONFIRMED) + ": the posting run ended without a result", clock.instant())));
	}

	private JobOutcome failed(Post post, PublishException e) {
		Post failed = post.failed(e.code() + ": " + e.getMessage(), clock.instant());
		return JobOutcome.failed(FailureKind.PERMANENT, e.code(), e.getMessage()).withCommit(() -> posts.save(failed));
	}

	private static PostView view(Post p) {
		return new PostView(p.id(), p.explainerId(), p.kind().name(), p.status().name(), p.permalink(), p.failure(), p.createdAt());
	}

	@Component
	static class Publish implements JobHandler {
		private final PublishingService service;
		Publish(PublishingService service) { this.service = service; }
		@Override public JobType type() { return JobType.PUBLISH_INSTAGRAM; }
		@Override public JobOutcome handle(JobContext context) { return service.publish(context); }
		@Override public void abandoned(JobContext context, String code) { service.giveUp(context, code); }
	}

}
