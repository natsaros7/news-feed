package org.poc.newsfeed.post.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TimelinePageTest {

    private static Post post(final long id) {
        return new Post(id, 1, new PostText("hi"), Instant.EPOCH);
    }

    @Test
    void should_pointToLastId_when_pageFull() {
        assertThat(TimelinePage.of(List.of(post(9), post(4)), PageRequest.of(null, 2)).nextCursor()).isEqualTo(4);
    }

    @Test
    void should_haveNoCursor_when_pageNotFull() {
        assertThat(TimelinePage.of(List.of(post(9)), PageRequest.of(null, 2)).nextCursor()).isNull();
        assertThat(TimelinePage.of(List.of(), PageRequest.of(null, 2)).nextCursor()).isNull();
    }

    @Test
    void should_keepItems_when_sourceListChanges() {
        final var source = new ArrayList<>(List.of(post(9)));
        final var page = TimelinePage.of(source, PageRequest.of(null, 2));

        source.clear();

        assertThat(page.items()).containsExactly(post(9));
    }
}
