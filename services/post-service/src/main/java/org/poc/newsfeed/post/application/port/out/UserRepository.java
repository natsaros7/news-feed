package org.poc.newsfeed.post.application.port.out;

import org.poc.newsfeed.post.domain.User;
import org.poc.newsfeed.post.domain.UserName;

public interface UserRepository {

    User insert(UserName name);
}
