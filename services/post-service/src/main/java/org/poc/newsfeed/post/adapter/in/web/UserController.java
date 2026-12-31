package org.poc.newsfeed.post.adapter.in.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.poc.newsfeed.post.application.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class UserController {

    record CreateUserRequest(@NotNull String name) {
    }

    record UserResponse(long id, String name) {
    }

    private final UserService users;

    UserController(final UserService users) {
        this.users = users;
    }

    @PostMapping("/api/users")
    @ResponseStatus(HttpStatus.CREATED)
    UserResponse create(@Valid @RequestBody final CreateUserRequest request) {
        final var user = users.create(request.name());
        return new UserResponse(user.id(), user.name().value());
    }
}
