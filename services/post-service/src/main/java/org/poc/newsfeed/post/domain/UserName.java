package org.poc.newsfeed.post.domain;

public record UserName(String value) {

    private static final int MAX_CHARACTERS = 50;

    public UserName {
        TextRule.check("name", value, MAX_CHARACTERS);
    }
}
