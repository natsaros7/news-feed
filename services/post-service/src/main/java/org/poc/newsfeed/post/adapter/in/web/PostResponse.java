package org.poc.newsfeed.post.adapter.in.web;

import java.time.Instant;
import org.poc.newsfeed.post.domain.Post;

record PostResponse(long id, long authorId, String text, Instant createdAt) {

    static PostResponse of(final Post post) {
        return new PostResponse(post.id(), post.authorId(), post.text().value(), post.createdAt());
    }
}
