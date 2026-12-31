package org.poc.newsfeed.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class UserApiIT {

    @LocalServerPort
    private int port;

    @Test
    void should_createUser_when_nameValid() {
        final var answer = new TestApi(port).call("POST", "/api/users", "{\"name\":\"Ada\"}");

        assertThat(answer.status()).isEqualTo(201);
        assertThat(answer.body().get("id").asLong()).isPositive();
        assertThat(answer.body().get("name").asString()).isEqualTo("Ada");
        assertThat(answer.body().size()).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"name\":null}"})
    void should_answer400_when_nameMissing(final String json) {
        final var answer = new TestApi(port).call("POST", "/api/users", json);

        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.body().get("detail").asString()).isEqualTo("name must be present");
    }

    @Test
    void should_answer400_when_nameTooLong() {
        final var answer = new TestApi(port).call("POST", "/api/users", "{\"name\":\"" + "a".repeat(51) + "\"}");

        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.body().get("detail").asString()).isEqualTo("name must have 1 to 50 characters");
    }
}
