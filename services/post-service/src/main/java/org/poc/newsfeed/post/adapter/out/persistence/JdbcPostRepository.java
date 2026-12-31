package org.poc.newsfeed.post.adapter.out.persistence;

import org.poc.newsfeed.post.application.port.out.PostRepository;
import org.poc.newsfeed.post.domain.Post;
import org.poc.newsfeed.post.domain.PostText;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPostRepository implements PostRepository {

    private final JdbcClient jdbc;

    JdbcPostRepository(final JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Post insert(final long authorId, final PostText text) {
        return ForeignKeys.unknownUserIfBroken(() -> jdbc
                .sql("INSERT INTO posts (author_id, body) VALUES (?, ?) RETURNING id, author_id, body, created_at")
                .param(authorId).param(text.value())
                .query(PostRow::map).single());
    }

    @Override
    public void delete(final long id) {
        jdbc.sql("DELETE FROM posts WHERE id = ?").param(id).update();
    }
}
