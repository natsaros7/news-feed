package org.poc.newsfeed.post.adapter.out.persistence;

import java.util.List;
import org.poc.newsfeed.post.application.port.out.UserRepository;
import org.poc.newsfeed.post.domain.User;
import org.poc.newsfeed.post.domain.UserName;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcUserRepository implements UserRepository {

    private final JdbcClient jdbc;

    JdbcUserRepository(final JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public User insert(final UserName name) {
        final long id = jdbc.sql("INSERT INTO users (name) VALUES (?) RETURNING id").param(name.value())
                .query(Long.class).single();
        return new User(id, name);
    }

    // NO KEY: a plain FOR UPDATE would also block others from following this user, and this user from posting
    @Override
    public boolean lock(final long id) {
        return jdbc.sql("SELECT id FROM users WHERE id = ? FOR NO KEY UPDATE").param(id)
                .query(Long.class).optional().isPresent();
    }

    @Override
    public boolean allExist(final Long... ids) {
        return jdbc.sql("SELECT count(*) FROM users WHERE id IN (:ids)").param("ids", List.of(ids))
                .query(Long.class).single() == ids.length;
    }
}
