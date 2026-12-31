package org.poc.newsfeed.post.domain;

/** Asks for the newest {@code limit} posts with an id below {@code cursor}. */
public record PageRequest(long cursor, int limit) {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 50;

    public PageRequest {
        if (cursor < 1) {
            throw new InvalidInputException("cursor must be a positive number");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new InvalidInputException("limit must be 1 to " + MAX_LIMIT);
        }
    }

    public static PageRequest of(final Long cursor, final Integer limit) {
        return new PageRequest(cursor == null ? Long.MAX_VALUE : cursor, limit == null ? DEFAULT_LIMIT : limit);
    }
}
