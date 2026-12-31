package org.poc.newsfeed.post.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.poc.newsfeed.post.application.port.out.TimelineQuery;
import org.poc.newsfeed.post.application.port.out.UserRepository;
import org.poc.newsfeed.post.domain.PageRequest;
import org.poc.newsfeed.post.domain.Post;
import org.poc.newsfeed.post.domain.PostText;
import org.poc.newsfeed.post.domain.UnknownUserException;

class TimelineServiceTest {

    private static final PageRequest FIRST = PageRequest.of(null, 1);

    private final TimelineQuery query = mock(TimelineQuery.class);
    private final UserRepository users = mock(UserRepository.class);
    private final TimelineService service = new TimelineService(query, users);

    @Test
    void should_notCheckUser_when_postsFound() {
        final var post = new Post(9, 2, new PostText("hi"), Instant.EPOCH);
        when(query.newest(1, FIRST)).thenReturn(List.of(post));

        final var page = service.read(1, FIRST);

        assertThat(page.items()).containsExactly(post);
        assertThat(page.nextCursor()).isEqualTo(9);
        verifyNoInteractions(users);
    }

    @Test
    void should_tellUnknownUserFromEmptyTimeline_when_noPosts() {
        when(query.newest(1, FIRST)).thenReturn(List.of());
        when(users.allExist(1L)).thenReturn(true, false);

        assertThat(service.read(1, FIRST).items()).isEmpty();
        assertThatThrownBy(() -> service.read(1, FIRST)).isInstanceOf(UnknownUserException.class);
    }
}
