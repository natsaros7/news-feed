package org.poc.newsfeed.post.adapter.out.persistence;

import org.poc.newsfeed.post.application.port.out.FollowRepository;
import org.poc.newsfeed.post.domain.Follow;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcFollowRepository implements FollowRepository {

    private final JdbcClient jdbc;

    JdbcFollowRepository(final JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insert(final Follow follow) {
        return ForeignKeys.unknownUserIfBroken(() -> jdbc
                .sql("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
                .param(follow.followerId()).param(follow.followeeId()).update() == 1);
    }

    @Override
    public boolean delete(final Follow follow) {
        return jdbc.sql("DELETE FROM follows WHERE follower_id = ? AND followee_id = ?")
                .param(follow.followerId()).param(follow.followeeId()).update() == 1;
    }

    @Override
    public long countOf(final long followerId) {
        return jdbc.sql("SELECT count(*) FROM follows WHERE follower_id = ?").param(followerId)
                .query(Long.class).single();
    }
}
