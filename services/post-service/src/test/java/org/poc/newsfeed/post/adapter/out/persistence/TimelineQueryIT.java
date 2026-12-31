package org.poc.newsfeed.post.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.IntStream;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.Tuple;
import org.poc.newsfeed.post.domain.Follow;
import org.poc.newsfeed.post.domain.PageRequest;
import org.poc.newsfeed.post.domain.Post;
import org.poc.newsfeed.post.domain.PostText;
import org.poc.newsfeed.post.domain.TimelinePage;
import org.poc.newsfeed.post.domain.UserName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class TimelineQueryIT {

    private static final int USERS = 5;

    enum Kind { FOLLOW, UNFOLLOW, POST, DELETE }

    record Step(Kind kind, int user, int other) {
    }

    private final JdbcTimelineQuery query = new JdbcTimelineQuery(TestDatabase.JDBC);

    @Property(tries = 100)
    void should_equalModel_when_usersFollowPostAndDelete(@ForAll("histories") final List<Step> history) {
        final var world = new World();
        history.forEach(world::apply);

        for (final long reader : world.users) {
            assertThat(query.newest(reader, PageRequest.of(null, 50)))
                    .isEqualTo(world.timeline(reader).stream().limit(50).toList());
        }
    }

    @Property(tries = 20)
    void should_showEveryPostOnce_when_postsAreAddedBetweenPages(@ForAll("histories") final List<Step> history) {
        final var world = new World();
        history.forEach(world::apply);
        final long reader = world.users.getFirst();
        final long author = world.users.getLast();
        world.follow(reader, author);

        for (int limit = 1; limit <= 50; limit++) {
            final var expected = world.timeline(reader);
            final var added = new ArrayList<Long>();
            final var seen = new ArrayList<Post>();
            Long cursor = null;
            do {
                final var request = PageRequest.of(cursor, limit);
                final var page = TimelinePage.of(query.newest(reader, request), request);
                seen.addAll(page.items());
                cursor = page.nextCursor();
                added.add(world.post(author));
            } while (cursor != null);

            assertThat(seen).as("limit %d", limit).isEqualTo(expected);
            added.forEach(world::delete);
        }
    }

    /** The driver may use a plan for these values or one for any values, so both have to be bounded. */
    @Example
    void should_readBoundedRows_when_authorsHaveManyPosts() {
        TestDatabase.clear();
        final var jdbc = TestDatabase.JDBC;
        jdbc.sql("INSERT INTO users (id, name) SELECT i, 'user' FROM generate_series(1, 51) i").update();
        jdbc.sql("""
                INSERT INTO posts (author_id, body)
                SELECT author, 'text' FROM generate_series(1, 50) author, generate_series(1, 1000) n
                ORDER BY author, n""").update();
        // the followed authors have the oldest posts, so a walk from the newest post reads 45,000 others first
        jdbc.sql("INSERT INTO follows (follower_id, followee_id) SELECT 51, i FROM generate_series(1, 5) i").update();
        jdbc.sql("ANALYZE").update();
        jdbc.sql("PREPARE timeline (bigint, bigint, bigint) AS " + JdbcTimelineQuery.SQL
                .replace(":reader", "$1").replace(":cursor", "$2").replace(":limit", "$3")).update();
        try {
            for (final var mode : List.of("force_custom_plan", "force_generic_plan")) {
                jdbc.sql("SET plan_cache_mode = " + mode).update();
                assertBounded(mode, jdbc.sql("EXPLAIN (ANALYZE, FORMAT JSON) EXECUTE timeline (51, "
                        + Long.MAX_VALUE + ", 20)").query(String.class).single());
            }
        } finally {
            jdbc.sql("RESET plan_cache_mode").update();
            jdbc.sql("DEALLOCATE timeline").update();
        }
    }

    private static void assertBounded(final String mode, final String json) {
        final var nodes = new ArrayList<JsonNode>();
        collect(JsonMapper.builder().build().readTree(json).get(0).get("Plan"), nodes);

        final var perAuthor = nodes.stream()
                .filter(node -> node.path("Index Name").asString("").equals("posts_author_id_id_idx")).toList();
        assertThat(perAuthor).as("%s: %s", mode, json).hasSize(1);
        assertThat(perAuthor.getFirst().get("Actual Loops").asDouble()).isEqualTo(5);
        assertThat(perAuthor.getFirst().get("Actual Rows").asDouble()).isLessThanOrEqualTo(20);
        assertThat(nodes).as("%s: %s", mode, json)
                .allMatch(node -> node.path("Rows Removed by Filter").asDouble(0) == 0)
                .noneMatch(node -> node.path("Node Type").asString("").equals("Seq Scan")
                        && node.path("Relation Name").asString("").equals("posts"));
    }

    private static void collect(final JsonNode node, final List<JsonNode> into) {
        into.add(node);
        node.path("Plans").forEach(child -> collect(child, into));
    }

    @Provide
    Arbitrary<List<Step>> histories() {
        final var user = Arbitraries.integers().between(0, USERS - 1);
        return Combinators.combine(
                        Arbitraries.frequency(
                                Tuple.of(3, Kind.FOLLOW), Tuple.of(1, Kind.UNFOLLOW),
                                Tuple.of(6, Kind.POST), Tuple.of(1, Kind.DELETE)),
                        user, user)
                .as(Step::new).list().ofMaxSize(80);
    }

    /** Does every step in the database and in a plain in-memory model. */
    private static final class World {

        private final JdbcFollowRepository followRows = new JdbcFollowRepository(TestDatabase.JDBC);
        private final JdbcPostRepository postRows = new JdbcPostRepository(TestDatabase.JDBC);
        private final List<Long> users;
        private final Set<Follow> follows = new HashSet<>();
        private final TreeMap<Long, Post> posts = new TreeMap<>();

        World() {
            TestDatabase.clear();
            final var userRows = new JdbcUserRepository(TestDatabase.JDBC);
            users = IntStream.range(0, USERS).mapToObj(i -> userRows.insert(new UserName("user")).id()).toList();
        }

        void apply(final Step step) {
            final long user = users.get(step.user());
            final long other = users.get(step.other());
            switch (step.kind()) {
                case FOLLOW -> follow(user, other);
                case UNFOLLOW -> unfollow(user, other);
                case POST -> post(user);
                case DELETE -> posts.keySet().stream().skip(step.other()).findFirst().ifPresent(this::delete);
            }
        }

        void follow(final long user, final long other) {
            if (user != other) {
                final var follow = new Follow(user, other);
                assertThat(followRows.insert(follow)).isEqualTo(follows.add(follow));
            }
        }

        void unfollow(final long user, final long other) {
            if (user != other) {
                final var follow = new Follow(user, other);
                assertThat(followRows.delete(follow)).isEqualTo(follows.remove(follow));
            }
        }

        long post(final long author) {
            final var post = postRows.insert(author, new PostText("text"));
            posts.put(post.id(), post);
            return post.id();
        }

        void delete(final long id) {
            postRows.delete(id);
            posts.remove(id);
        }

        List<Post> timeline(final long reader) {
            return posts.descendingMap().values().stream()
                    .filter(post -> post.authorId() != reader && follows.contains(new Follow(reader, post.authorId())))
                    .toList();
        }
    }
}
