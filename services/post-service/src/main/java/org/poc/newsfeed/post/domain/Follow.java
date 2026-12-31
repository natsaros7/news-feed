package org.poc.newsfeed.post.domain;

public record Follow(long followerId, long followeeId) {

    /** The timeline query does one index lookup per followed account, so this bounds its cost. */
    public static final int MAX_PER_USER = 5_000;

    public Follow {
        if (followerId == followeeId) {
            throw new InvalidInputException("a user cannot follow themselves");
        }
    }
}
