package org.poc.newsfeed.post.domain;

/** A broken input rule. The message goes to the client, so it names the rule and never repeats the input. */
public class InvalidInputException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidInputException(final String rule) {
        super(rule);
    }
}
