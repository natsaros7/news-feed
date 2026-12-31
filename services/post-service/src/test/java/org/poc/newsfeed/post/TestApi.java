package org.poc.newsfeed.post;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls the running service as a client would. Error answers are values here, not exceptions. */
record TestApi(int port) {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    record Answer(int status, String contentType, JsonNode body) {
    }

    Answer call(final String method, final String path, final String json) {
        final var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(60)).header("Content-Type", "application/json")
                .method(method, json == null ? BodyPublishers.noBody() : BodyPublishers.ofString(json)).build();
        try {
            final var response = HTTP.send(request, BodyHandlers.ofString());
            return new Answer(response.statusCode(), response.headers().firstValue("Content-Type").orElse(""),
                    JSON.readTree(response.body().isEmpty() ? "null" : response.body()));
        } catch (final IOException e) {
            throw new IllegalStateException(e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    long createUser() {
        return call("POST", "/api/users", "{\"name\":\"user-" + UUID.randomUUID() + "\"}").body().get("id").asLong();
    }

    long createPost(final long authorId, final String text) {
        return call("POST", "/api/posts", "{\"authorId\":" + authorId + ",\"text\":\"" + text + "\"}")
                .body().get("id").asLong();
    }

    int follow(final long follower, final long followee) {
        return call("PUT", "/api/users/" + follower + "/following/" + followee, null).status();
    }

    int unfollow(final long follower, final long followee) {
        return call("DELETE", "/api/users/" + follower + "/following/" + followee, null).status();
    }

    Answer timeline(final long reader, final String query) {
        return call("GET", "/api/users/" + reader + "/timeline" + query, null);
    }
}
