package com.aifashion.publishing.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.explainer.api.Explainers;
import com.aifashion.publishing.application.port.PostRepository;
import com.aifashion.publishing.domain.Post;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "app.scheduling.enabled=false")
@Import(TestcontainersConfiguration.class)
class PostRepositoryIntegrationTest {

	@Autowired PostRepository posts;
	@Autowired Explainers explainers;

	/** The database itself refuses a second live post of a piece: this is what makes posting twice impossible. */
	@Test
	void onePendingOrPublishedPostPerPieceAndKind() {
		UUID explainerId = explainers.create("게시 테스트 주제", null).id();
		Instant now = Instant.parse("2026-11-20T00:00:00Z");
		Post first = Post.request(UUID.randomUUID(), explainerId, Post.Kind.CAROUSEL, UUID.randomUUID(), now);
		posts.insert(first, null);
		assertThatThrownBy(() -> posts.insert(Post.request(UUID.randomUUID(), explainerId, Post.Kind.CAROUSEL, UUID.randomUUID(), now), null))
			.isInstanceOf(DuplicateKeyException.class);
		// the reel of the same piece is its own post
		posts.insert(Post.request(UUID.randomUUID(), explainerId, Post.Kind.REEL, UUID.randomUUID(), now), null);

		posts.save(first.withContainer("c1", now).published("m1", "https://www.instagram.com/p/x/", now));
		assertThatThrownBy(() -> posts.insert(Post.request(UUID.randomUUID(), explainerId, Post.Kind.CAROUSEL, UUID.randomUUID(), now), null))
			.isInstanceOf(DuplicateKeyException.class);
		Post stored = posts.find(first.id()).orElseThrow();
		assertThat(stored.status()).isEqualTo(Post.Status.PUBLISHED);
		assertThat(stored.containerId()).isEqualTo("c1");
		assertThat(posts.unannounced()).extracting(Post::id).contains(first.id());
		posts.announced(first.id());
		assertThat(posts.unannounced()).extracting(Post::id).doesNotContain(first.id());

		// after a failure another try is allowed
		Post reel = posts.ofExplainer(explainerId).stream().filter(p -> p.kind() == Post.Kind.REEL).findFirst().orElseThrow();
		posts.save(reel.failed("INSTAGRAM_190: token expired", now));
		posts.insert(Post.request(UUID.randomUUID(), explainerId, Post.Kind.REEL, UUID.randomUUID(), now), null);
		assertThat(posts.ofExplainer(explainerId)).hasSize(3);
	}

	@Autowired com.aifashion.publishing.application.port.TokenRepository tokens;

	@Test
	void theTokenIsOneRowThatIsReplaced() {
		Instant now = Instant.parse("2026-11-27T00:00:00Z");
		tokens.save(new com.aifashion.publishing.application.port.TokenRepository.StoredToken("h1", "t1", null, null, now));
		tokens.save(new com.aifashion.publishing.application.port.TokenRepository.StoredToken("h1", "t2", now, now.plusSeconds(60), now));
		var stored = tokens.find().orElseThrow();
		assertThat(stored.accessToken()).isEqualTo("t2");
		assertThat(stored.expiresAt()).isEqualTo(now.plusSeconds(60));
	}

}
