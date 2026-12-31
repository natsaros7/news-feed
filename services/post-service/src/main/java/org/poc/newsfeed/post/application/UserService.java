package org.poc.newsfeed.post.application;

import org.poc.newsfeed.post.application.port.out.UserRepository;
import org.poc.newsfeed.post.domain.User;
import org.poc.newsfeed.post.domain.UserName;
import org.springframework.transaction.annotation.Transactional;

public class UserService {

    private final UserRepository users;

    public UserService(final UserRepository users) {
        this.users = users;
    }

    @Transactional
    public User create(final String name) {
        return users.insert(new UserName(name));
    }
}
