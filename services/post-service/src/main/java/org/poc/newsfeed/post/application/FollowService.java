package org.poc.newsfeed.post.application;

import org.poc.newsfeed.post.application.port.out.FollowRepository;
import org.poc.newsfeed.post.application.port.out.UserRepository;
import org.poc.newsfeed.post.domain.Follow;
import org.poc.newsfeed.post.domain.FollowLimitException;
import org.poc.newsfeed.post.domain.UnknownUserException;
import org.springframework.transaction.annotation.Transactional;

public class FollowService {

    private final UserRepository users;
    private final FollowRepository follows;

    public FollowService(final UserRepository users, final FollowRepository follows) {
        this.users = users;
        this.follows = follows;
    }

    /** Inserts first and counts after: the exception rolls the insert back, and the lock keeps the count right. */
    @Transactional
    public void follow(final Follow follow) {
        if (!users.lock(follow.followerId())) {
            throw new UnknownUserException();
        }
        if (follows.insert(follow) && follows.countOf(follow.followerId()) > Follow.MAX_PER_USER) {
            throw new FollowLimitException();
        }
    }

    @Transactional
    public void unfollow(final Follow follow) {
        if (!follows.delete(follow) && !users.allExist(follow.followerId(), follow.followeeId())) {
            throw new UnknownUserException();
        }
    }
}
