package org.poc.newsfeed.post.application.port.out;

import java.util.List;
import org.poc.newsfeed.post.domain.PageRequest;
import org.poc.newsfeed.post.domain.Post;

public interface TimelineQuery {

    /** The posts of the accounts the reader follows, highest id first. Empty also for an unknown reader. */
    List<Post> newest(long readerId, PageRequest page);
}
