package org.poc.newsfeed.post.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PageRequestTest {

    @Test
    void should_startAtNewestWith20_when_nothingGiven() {
        assertThat(PageRequest.of(null, null)).isEqualTo(new PageRequest(Long.MAX_VALUE, 20));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 50})
    void should_accept_when_limitAtItsBounds(final int limit) {
        assertThat(PageRequest.of(1L, limit)).isEqualTo(new PageRequest(1, limit));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 51})
    void should_reject_when_limitOutOfBounds(final int limit) {
        assertThatThrownBy(() -> PageRequest.of(null, limit)).isInstanceOf(InvalidInputException.class)
                .hasMessage("limit must be 1 to 50");
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0})
    void should_reject_when_cursorNotPositive(final long cursor) {
        assertThatThrownBy(() -> PageRequest.of(cursor, null)).isInstanceOf(InvalidInputException.class)
                .hasMessage("cursor must be a positive number");
    }
}
