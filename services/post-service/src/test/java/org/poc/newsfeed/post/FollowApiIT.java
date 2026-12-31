package org.poc.newsfeed.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class FollowApiIT {

    private static final long UNKNOWN = 999_999_999L;

    @LocalServerPort
    private int port;
    @Autowired
    private JdbcClient jdbc;
    private TestApi api;

    @BeforeEach
    void connect() {
        api = new TestApi(port);
    }

    @Test
    void should_answer204_when_followAndUnfollowRepeated() {
        final long a = api.createUser();
        final long b = api.createUser();

        assertThat(api.follow(a, b)).isEqualTo(204);
        assertThat(api.follow(a, b)).isEqualTo(204);
        assertThat(followsOf(a)).isEqualTo(1);
        assertThat(api.unfollow(a, b)).isEqualTo(204);
        assertThat(api.unfollow(a, b)).isEqualTo(204);
        assertThat(followsOf(a)).isZero();
    }

    @Test
    void should_answer400_when_followingYourself() {
        final long a = api.createUser();

        assertThat(api.follow(a, a)).isEqualTo(400);
        assertThat(api.unfollow(a, a)).isEqualTo(400);
    }

    @Test
    void should_answer404_when_eitherUserUnknown() {
        final long a = api.createUser();

        assertThat(api.follow(a, UNKNOWN)).isEqualTo(404);
        assertThat(api.follow(UNKNOWN, a)).isEqualTo(404);
        assertThat(api.unfollow(a, UNKNOWN)).isEqualTo(404);
        assertThat(api.unfollow(UNKNOWN, a)).isEqualTo(404);
    }

    @Test
    void should_stopAtLimit_when_followsAreConcurrent() throws Exception {
        final long follower = api.createUser();
        followNewUsers(follower, 4_990);
        final var targets = LongStream.range(0, 32).map(i -> api.createUser()).boxed().toList();
        final var start = new CountDownLatch(1);

        final List<Integer> answers;
        try (var threads = Executors.newFixedThreadPool(32)) {
            final var running = targets.stream().map(target -> threads.submit((Callable<Integer>) () -> {
                start.await();
                return api.follow(follower, target);
            })).toList();
            start.countDown();
            answers = running.stream().map(future -> {
                try {
                    return future.get();
                } catch (final Exception e) {
                    throw new AssertionError(e);
                }
            }).toList();
        }

        assertThat(answers).filteredOn(status -> status == 204).hasSize(10);
        assertThat(answers).filteredOn(status -> status == 409).hasSize(22);
        assertThat(followsOf(follower)).isEqualTo(5_000);
    }

    @Test
    void should_accept_when_repeatedAtLimit() {
        final long follower = api.createUser();
        final long followed = api.createUser();
        api.follow(follower, followed);
        followNewUsers(follower, 4_999);

        assertThat(api.follow(follower, followed)).isEqualTo(204);
        assertThat(api.follow(follower, api.createUser())).isEqualTo(409);
        assertThat(followsOf(follower)).isEqualTo(5_000);
    }

    private void followNewUsers(final long follower, final int count) {
        jdbc.sql("""
                WITH created AS (INSERT INTO users (name) SELECT 'followed' FROM generate_series(1, :count) RETURNING id)
                INSERT INTO follows (follower_id, followee_id) SELECT :follower, id FROM created""")
                .param("count", count).param("follower", follower).update();
    }

    private long followsOf(final long follower) {
        return jdbc.sql("SELECT count(*) FROM follows WHERE follower_id = ?").param(follower)
                .query(Long.class).single();
    }
}
