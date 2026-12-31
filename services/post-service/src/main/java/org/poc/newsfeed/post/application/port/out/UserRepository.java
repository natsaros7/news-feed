package org.poc.newsfeed.post.application.port.out;

import org.poc.newsfeed.post.domain.User;
import org.poc.newsfeed.post.domain.UserName;

public interface UserRepository {

    User insert(UserName name);

    /** Makes other follows by this user wait until the transaction ends. False when the user does not exist. */
    boolean lock(long id);

    /** Expects different ids. */
    boolean allExist(Long... ids);
}
