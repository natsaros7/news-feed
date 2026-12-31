package org.poc.newsfeed.post.application;

import org.poc.newsfeed.post.application.port.out.PostRepository;
import org.poc.newsfeed.post.domain.Post;
import org.poc.newsfeed.post.domain.PostText;
import org.springframework.transaction.annotation.Transactional;

public class PostService {

    private final PostRepository posts;

    public PostService(final PostRepository posts) {
        this.posts = posts;
    }

    @Transactional
    public Post create(final long authorId, final String text) {
        return posts.insert(authorId, new PostText(text));
    }

    @Transactional
    public void delete(final long id) {
        posts.delete(id);
    }
}
