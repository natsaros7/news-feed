package org.poc.newsfeed.post.application.port.out;

import org.poc.newsfeed.post.domain.Follow;

public interface FollowRepository {

    /**
     * @return false when it was there already
     * @throws org.poc.newsfeed.post.domain.UnknownUserException when one of the users does not exist
     */
    boolean insert(Follow follow);

    /** @return false when there was nothing to delete */
    boolean delete(Follow follow);

    long countOf(long followerId);
}
