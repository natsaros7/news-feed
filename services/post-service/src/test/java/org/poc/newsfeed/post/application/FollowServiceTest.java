package org.poc.newsfeed.post.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.poc.newsfeed.post.application.port.out.FollowRepository;
import org.poc.newsfeed.post.application.port.out.UserRepository;
import org.poc.newsfeed.post.domain.Follow;
import org.poc.newsfeed.post.domain.FollowLimitException;
import org.poc.newsfeed.post.domain.UnknownUserException;

class FollowServiceTest {

    private static final Follow FOLLOW = new Follow(1, 2);

    private final UserRepository users = mock(UserRepository.class);
    private final FollowRepository follows = mock(FollowRepository.class);
    private final FollowService service = new FollowService(users, follows);

    @BeforeEach
    void userExists() {
        when(users.lock(1)).thenReturn(true);
        when(follows.insert(FOLLOW)).thenReturn(true);
    }

    @Test
    void should_accept_when_followIsTheLastAllowed() {
        when(follows.countOf(1)).thenReturn(5_000L);

        assertThatCode(() -> service.follow(FOLLOW)).doesNotThrowAnyException();
    }

    @Test
    void should_refuse_when_followExceedsLimit() {
        when(follows.countOf(1)).thenReturn(5_001L);

        assertThatThrownBy(() -> service.follow(FOLLOW)).isInstanceOf(FollowLimitException.class);
    }

    @Test
    void should_notCount_when_alreadyFollowed() {
        when(follows.insert(FOLLOW)).thenReturn(false);

        service.follow(FOLLOW);

        verify(follows, never()).countOf(anyLong());
    }

    @Test
    void should_storeNothing_when_followerUnknown() {
        when(users.lock(1)).thenReturn(false);

        assertThatThrownBy(() -> service.follow(FOLLOW)).isInstanceOf(UnknownUserException.class);
        verify(follows, never()).insert(any());
    }

    @Test
    void should_checkUsers_when_nothingUnfollowed() {
        when(users.allExist(1L, 2L)).thenReturn(true, false);

        assertThatCode(() -> service.unfollow(FOLLOW)).doesNotThrowAnyException();
        assertThatThrownBy(() -> service.unfollow(FOLLOW)).isInstanceOf(UnknownUserException.class);
    }

    @Test
    void should_notCheckUsers_when_unfollowed() {
        when(follows.delete(FOLLOW)).thenReturn(true);

        service.unfollow(FOLLOW);

        verify(users, never()).allExist(1L, 2L);
    }
}
