package org.poc.newsfeed.post.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class FollowTest {

    @Test
    void should_accept_when_usersDiffer() {
        final var follow = new Follow(1, 2);

        assertThat(follow.followerId()).isEqualTo(1);
        assertThat(follow.followeeId()).isEqualTo(2);
    }

    @Test
    void should_reject_when_followingYourself() {
        assertThatThrownBy(() -> new Follow(7, 7)).isInstanceOf(InvalidInputException.class)
                .hasMessage("a user cannot follow themselves");
    }
}
