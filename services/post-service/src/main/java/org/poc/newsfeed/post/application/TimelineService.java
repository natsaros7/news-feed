package org.poc.newsfeed.post.application;

import org.poc.newsfeed.post.application.port.out.TimelineQuery;
import org.poc.newsfeed.post.application.port.out.UserRepository;
import org.poc.newsfeed.post.domain.PageRequest;
import org.poc.newsfeed.post.domain.TimelinePage;
import org.poc.newsfeed.post.domain.UnknownUserException;

public class TimelineService {

    private final TimelineQuery query;
    private final UserRepository users;

    public TimelineService(final TimelineQuery query, final UserRepository users) {
        this.query = query;
        this.users = users;
    }

    public TimelinePage read(final long readerId, final PageRequest request) {
        final var posts = query.newest(readerId, request);
        if (posts.isEmpty() && !users.allExist(readerId)) {
            throw new UnknownUserException();
        }
        return TimelinePage.of(posts, request);
    }
}
