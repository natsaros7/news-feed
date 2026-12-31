package org.poc.newsfeed.post.adapter.out.persistence;

import java.util.List;
import org.poc.newsfeed.post.application.port.out.TimelineQuery;
import org.poc.newsfeed.post.domain.PageRequest;
import org.poc.newsfeed.post.domain.Post;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads at most {@code limit} index entries per followed account, however many posts exist (ADR 0004). */
@Repository
class JdbcTimelineQuery implements TimelineQuery {

    static final String SQL = """
            SELECT p.id, p.author_id, p.body, p.created_at
            FROM (SELECT t.id
                  FROM follows f
                  CROSS JOIN LATERAL (SELECT id FROM posts
                                      WHERE author_id = f.followee_id AND id < :cursor
                                      ORDER BY id DESC LIMIT :limit) t
                  WHERE f.follower_id = :reader
                  ORDER BY t.id DESC LIMIT :limit) newest
            JOIN posts p ON p.id = newest.id
            ORDER BY p.id DESC""";

    private final JdbcClient jdbc;

    JdbcTimelineQuery(final JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Post> newest(final long readerId, final PageRequest page) {
        return jdbc.sql(SQL).param("reader", readerId).param("cursor", page.cursor()).param("limit", page.limit())
                .query(PostRow::map).list();
    }
}
