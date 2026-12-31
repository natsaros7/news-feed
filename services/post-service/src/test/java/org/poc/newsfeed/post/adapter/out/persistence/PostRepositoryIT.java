package org.poc.newsfeed.post.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.poc.newsfeed.post.domain.PostText;
import org.poc.newsfeed.post.domain.UserName;

class PostRepositoryIT {

    private final JdbcPostRepository posts = new JdbcPostRepository(TestDatabase.JDBC);
    private final long author = new JdbcUserRepository(TestDatabase.JDBC).insert(new UserName("author")).id();

    @Property(tries = 300)
    void should_storeTextUnchanged_when_textAccepted(@ForAll("acceptedTexts") final String text) {
        final var stored = posts.insert(author, new PostText(text));

        final var read = TestDatabase.JDBC.sql("SELECT body FROM posts WHERE id = ?").param(stored.id())
                .query(String.class).single();

        assertThat(stored.text().value()).isEqualTo(text);
        assertThat(read).isEqualTo(text);
    }

    @Provide
    Arbitrary<String> acceptedTexts() {
        return Arbitraries.integers().between(1, Character.MAX_CODE_POINT)
                .filter(c -> c < Character.MIN_SURROGATE || c > Character.MAX_SURROGATE)
                .array(int[].class).ofMinSize(1).ofMaxSize(500)
                .map(points -> new String(points, 0, points.length))
                .filter(text -> !text.isBlank());
    }
}
