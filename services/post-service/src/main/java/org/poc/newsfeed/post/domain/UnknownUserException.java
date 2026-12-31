package org.poc.newsfeed.post.domain;

public class UnknownUserException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UnknownUserException() {
        super("User not found");
    }
}
