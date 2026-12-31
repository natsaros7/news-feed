package org.poc.newsfeed.post.adapter.in.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.poc.newsfeed.post.application.PostService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PostController {

    record CreatePostRequest(@NotNull Long authorId, @NotNull String text) {
    }

    private final PostService posts;

    PostController(final PostService posts) {
        this.posts = posts;
    }

    @PostMapping("/api/posts")
    @ResponseStatus(HttpStatus.CREATED)
    PostResponse create(@Valid @RequestBody final CreatePostRequest request) {
        return PostResponse.of(posts.create(request.authorId(), request.text()));
    }

    @DeleteMapping("/api/posts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable final long id) {
        posts.delete(id);
    }
}
