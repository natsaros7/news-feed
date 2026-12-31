package org.poc.newsfeed.post.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class PostTextTest {

    private static final String EMOJI = "\uD83D\uDE00";

    @ParameterizedTest
    @ValueSource(strings = {"a", EMOJI})
    void should_countCharacterOnce_when_atTheLimits(final String character) {
        assertThat(new PostText(character).value()).isEqualTo(character);
        assertThat(new PostText(character.repeat(500)).value()).isEqualTo(character.repeat(500));
        assertRejected(character.repeat(501), "text must have 1 to 500 characters");
    }

    @Test
    void should_keepTextUnchanged_when_spacesSurroundIt() {
        assertThat(new PostText("  hi \n").value()).isEqualTo("  hi \n");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\t\n"})
    void should_reject_when_missingOrBlank(final String raw) {
        assertRejected(raw, "text must not be blank");
    }

    @Test
    void should_reject_when_nulCharacter() {
        assertRejected("a\0b", "text must not contain the NUL character");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void should_reject_when_surrogateUnpaired(final int form) {
        final var raw = switch (form) {
            case 0 -> "a" + EMOJI.charAt(0);
            case 1 -> EMOJI.charAt(1) + "a";
            default -> "" + EMOJI.charAt(1) + EMOJI.charAt(0);
        };
        assertRejected(raw, "text must be valid Unicode");
    }

    private static void assertRejected(final String raw, final String message) {
        assertThatThrownBy(() -> new PostText(raw)).isInstanceOf(InvalidInputException.class).hasMessage(message);
    }
}
