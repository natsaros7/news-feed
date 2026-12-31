package org.poc.newsfeed.post.domain;

import java.util.List;

/** {@code nextCursor} is null when the page is not full. A full last page points to an empty one. */
public record TimelinePage(List<Post> items, Long nextCursor) {

    public TimelinePage {
        items = List.copyOf(items);
    }

    public static TimelinePage of(final List<Post> items, final PageRequest request) {
        return new TimelinePage(items, items.size() < request.limit() ? null : items.getLast().id());
    }
}
