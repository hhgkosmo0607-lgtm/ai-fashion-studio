package com.aifashion.publishing.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.publishing.domain.Post;

public interface PostRepository {

	void insert(Post post, UUID jobId);

	void save(Post post);

	void job(UUID postId, UUID jobId);

	Optional<Post> find(UUID id);

	Optional<UUID> jobOf(UUID postId);

	/** Newest first. */
	List<Post> ofExplainer(UUID explainerId);

	List<Post> unannounced();

	void announced(UUID postId);

}
