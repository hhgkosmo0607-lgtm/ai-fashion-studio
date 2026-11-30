package com.aifashion.publishing.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PostTest {

	@Test
	void aCarouselHasTwoToTwentyImagesAndAReelOneVideo() {
		assertThat(Post.problem(Post.Kind.CAROUSEL, 16, 0, "caption")).isNull();
		assertThat(Post.problem(Post.Kind.CAROUSEL, 1, 0, null)).contains("2 to 20");
		assertThat(Post.problem(Post.Kind.CAROUSEL, 21, 0, null)).contains("2 to 20");
		assertThat(Post.problem(Post.Kind.REEL, 0, 1, null)).isNull();
		assertThat(Post.problem(Post.Kind.REEL, 0, 0, null)).contains("one video");
		assertThat(Post.problem(Post.Kind.REEL, 0, 1, "가".repeat(2201))).contains("caption");
	}

}
