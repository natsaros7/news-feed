package org.poc.newsfeed.post.domain;

public class FollowLimitException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public FollowLimitException() {
        super("a user can follow at most " + Follow.MAX_PER_USER + " accounts");
    }
}
