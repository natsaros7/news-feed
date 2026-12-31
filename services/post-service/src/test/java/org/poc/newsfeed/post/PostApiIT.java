package org.poc.newsfeed.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class PostApiIT {

    @LocalServerPort
    private int port;

    @Test
    void should_createPost_when_authorExists() {
        final var api = new TestApi(port);
        final long author = api.createUser();

        final var answer = api.call("POST", "/api/posts", "{\"authorId\":" + author + ",\"text\":\" hi \\ud83d\\ude00\"}");

        assertThat(answer.status()).isEqualTo(201);
        assertThat(answer.body().get("id").asLong()).isPositive();
        assertThat(answer.body().get("authorId").asLong()).isEqualTo(author);
        assertThat(answer.body().get("text").asString()).isEqualTo(" hi \uD83D\uDE00");
        assertThat(Instant.parse(answer.body().get("createdAt").asString()))
                .isBetween(Instant.now().minus(Duration.ofMinutes(5)), Instant.now().plus(Duration.ofMinutes(5)));
    }

    @Test
    void should_answer404_when_authorUnknown() {
        final var answer = new TestApi(port).call("POST", "/api/posts", "{\"authorId\":999999999,\"text\":\"hi\"}");

        assertThat(answer.status()).isEqualTo(404);
        assertThat(answer.body().get("detail").asString()).isEqualTo("User not found");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            {"text":"hi"}                       | authorId must be present
            {"authorId":null,"text":"hi"}       | authorId must be present
            {"authorId":1}                      | text must be present
            {"authorId":1,"text":null}          | text must be present
            {"authorId":1,"text":" "}           | text must not be blank
            {"authorId":1,"text":"a\\u0000"}    | text must not contain the NUL character
            {"authorId":1,"text":"a\\ud83d"}    | text must be valid Unicode
            """)
    void should_answer400_when_inputBreaksRule(final String json, final String detail) {
        final var answer = new TestApi(port).call("POST", "/api/posts", json);

        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.body().get("detail").asString()).isEqualTo(detail);
    }

    @Test
    void should_answer204_when_postAlreadyGone() {
        final var api = new TestApi(port);
        final long post = api.createPost(api.createUser(), "hi");

        assertThat(api.call("DELETE", "/api/posts/" + post, null).status()).isEqualTo(204);
        assertThat(api.call("DELETE", "/api/posts/" + post, null).status()).isEqualTo(204);
    }
}
