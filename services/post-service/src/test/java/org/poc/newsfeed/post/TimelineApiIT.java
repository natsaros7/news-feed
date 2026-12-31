package org.poc.newsfeed.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import java.util.List;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class TimelineApiIT {

    @LocalServerPort
    private int port;
    private TestApi api;
    private long reader;
    private long author;

    @BeforeEach
    void readerFollowsAuthor() {
        api = new TestApi(port);
        reader = api.createUser();
        author = api.createUser();
        assertThat(api.follow(reader, author)).isEqualTo(204);
    }

    private List<Long> ids(final String query) {
        return StreamSupport.stream(api.timeline(reader, query).body().get("items").spliterator(), false)
                .map(item -> item.get("id").asLong()).toList();
    }

    @Test
    void should_pageNewestFirst_when_followedAccountPosted() {
        final long first = api.createPost(author, "one");
        final long second = api.createPost(author, "two");
        final long third = api.createPost(author, "three");
        api.createPost(reader, "my own");

        final var page = api.timeline(reader, "?limit=2");

        assertThat(ids("?limit=2")).containsExactly(third, second);
        assertThat(page.body().get("nextCursor").asLong()).isEqualTo(second);
        assertThat(page.body().get("items").get(0).get("text").asString()).isEqualTo("three");
        assertThat(ids("?limit=2&cursor=" + second)).containsExactly(first);
        assertThat(api.timeline(reader, "?limit=2&cursor=" + second).body().has("nextCursor")).isFalse();
    }

    @Test
    void should_hidePost_when_deleted() {
        final long kept = api.createPost(author, "kept");
        final long deleted = api.createPost(author, "deleted");

        assertThat(ids("")).containsExactly(deleted, kept);

        assertThat(api.call("DELETE", "/api/posts/" + deleted, null).status()).isEqualTo(204);

        assertThat(ids("")).containsExactly(kept);
    }

    @Test
    void should_hidePosts_when_authorUnfollowed() {
        final long post = api.createPost(author, "hi");
        assertThat(ids("")).containsExactly(post);

        assertThat(api.unfollow(reader, author)).isEqualTo(204);

        assertThat(ids("")).isEmpty();
    }

    @Test
    void should_answer404_when_userUnknown() {
        assertThat(api.timeline(999_999_999L, "").status()).isEqualTo(404);
    }

    @Test
    void should_answerEmpty_when_nothingFollowed() {
        final var answer = api.timeline(api.createUser(), "");

        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.body().get("items").isEmpty()).isTrue();
        assertThat(answer.body().has("nextCursor")).isFalse();
    }
}
