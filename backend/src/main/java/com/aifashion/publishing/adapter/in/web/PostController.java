package com.aifashion.publishing.adapter.in.web;

import java.util.List;
import java.util.UUID;

import com.aifashion.publishing.api.PostView;
import com.aifashion.publishing.api.Publishing;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Posting a piece to Instagram from the web app. */
@RestController
@RequestMapping("/api/v1/explainers/{id}/posts")
class PostController {

	private final Publishing publishing;

	PostController(Publishing publishing) {
		this.publishing = publishing;
	}

	/** @param available false until Instagram and the public store are configured */
	record PostsView(boolean available, List<PostView> posts) {
	}

	record PostRequest(String kind) {
	}

	@GetMapping
	PostsView posts(@PathVariable UUID id) {
		return new PostsView(publishing.available(), publishing.posts(id));
	}

	@PostMapping
	PostsView request(@PathVariable UUID id, @RequestBody PostRequest request) {
		publishing.request(id, request.kind());
		return posts(id);
	}

}
