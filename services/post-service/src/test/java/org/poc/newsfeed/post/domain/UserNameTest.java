package org.poc.newsfeed.post.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class UserNameTest {

    @Test
    void should_accept_when_lengthWithinLimits() {
        assertThat(new UserName("a").value()).isEqualTo("a");
        assertThat(new UserName("a".repeat(50)).value()).hasSize(50);
    }

    @Test
    void should_reject_when_longerThan50() {
        assertRejected("a".repeat(51), "name must have 1 to 50 characters");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void should_reject_when_missingOrBlank(final String raw) {
        assertRejected(raw, "name must not be blank");
    }

    @Test
    void should_reject_when_databaseCouldNotStoreIt() {
        assertRejected("a\0", "name must not contain the NUL character");
        assertRejected("a\uD83D", "name must be valid Unicode");
    }

    private static void assertRejected(final String raw, final String message) {
        assertThatThrownBy(() -> new UserName(raw)).isInstanceOf(InvalidInputException.class).hasMessage(message);
    }
}
