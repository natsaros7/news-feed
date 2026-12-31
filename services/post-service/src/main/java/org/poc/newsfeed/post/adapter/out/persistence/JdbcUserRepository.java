package org.poc.newsfeed.post.adapter.out.persistence;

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
}
