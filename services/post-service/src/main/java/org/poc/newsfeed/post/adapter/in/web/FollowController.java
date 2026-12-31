package org.poc.newsfeed.post.adapter.in.web;

import org.poc.newsfeed.post.application.FollowService;
import org.poc.newsfeed.post.domain.Follow;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class FollowController {

    private static final String PATH = "/api/users/{id}/following/{followeeId}";

    private final FollowService follows;

    FollowController(final FollowService follows) {
        this.follows = follows;
    }

    @PutMapping(PATH)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void follow(@PathVariable final long id, @PathVariable final long followeeId) {
        follows.follow(new Follow(id, followeeId));
    }

    @DeleteMapping(PATH)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unfollow(@PathVariable final long id, @PathVariable final long followeeId) {
        follows.unfollow(new Follow(id, followeeId));
    }
}
