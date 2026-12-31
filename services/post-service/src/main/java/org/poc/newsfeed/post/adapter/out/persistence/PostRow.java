package org.poc.newsfeed.post.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import org.poc.newsfeed.post.domain.Post;
import org.poc.newsfeed.post.domain.PostText;

final class PostRow {

    private PostRow() {
    }

    static Post map(final ResultSet rs, final int rowNumber) throws SQLException {
        return new Post(rs.getLong("id"), rs.getLong("author_id"), new PostText(rs.getString("body")),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
