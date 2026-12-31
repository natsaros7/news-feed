package org.poc.newsfeed.post.domain;

import java.time.Instant;

public record Post(long id, long authorId, PostText text, Instant createdAt) {
}
