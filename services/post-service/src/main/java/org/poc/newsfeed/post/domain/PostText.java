package org.poc.newsfeed.post.domain;

public record PostText(String value) {

    private static final int MAX_CHARACTERS = 500;

    public PostText {
        TextRule.check("text", value, MAX_CHARACTERS);
    }
}
