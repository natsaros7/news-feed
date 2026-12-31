package org.poc.newsfeed.post.domain;

/** What Postgres can store as text: it refuses NUL, and the driver refuses half a surrogate pair. Both would be a 500. */
final class TextRule {

    private TextRule() {
    }

    static void check(final String field, final String value, final int maxCharacters) {
        if (value == null || value.isBlank()) {
            throw new InvalidInputException(field + " must not be blank");
        }
        if (value.indexOf('\0') >= 0) {
            throw new InvalidInputException(field + " must not contain the NUL character");
        }
        // codePoints() passes an unpaired surrogate through as itself and joins a pair into one code point
        if (value.codePoints().anyMatch(c -> c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE)) {
            throw new InvalidInputException(field + " must be valid Unicode");
        }
        if (value.codePointCount(0, value.length()) > maxCharacters) {
            throw new InvalidInputException(field + " must have 1 to " + maxCharacters + " characters");
        }
    }
}
