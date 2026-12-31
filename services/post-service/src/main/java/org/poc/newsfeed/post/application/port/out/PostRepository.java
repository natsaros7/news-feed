package org.poc.newsfeed.post.application.port.out;

import org.poc.newsfeed.post.domain.Post;
import org.poc.newsfeed.post.domain.PostText;

public interface PostRepository {

    /** @throws org.poc.newsfeed.post.domain.UnknownUserException when the author does not exist */
    Post insert(long authorId, PostText text);

    void delete(long id);
}
