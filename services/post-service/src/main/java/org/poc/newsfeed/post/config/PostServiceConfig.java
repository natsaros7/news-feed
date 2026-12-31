package org.poc.newsfeed.post.config;

import org.poc.newsfeed.post.application.FollowService;
import org.poc.newsfeed.post.application.PostService;
import org.poc.newsfeed.post.application.TimelineService;
import org.poc.newsfeed.post.application.UserService;
import org.poc.newsfeed.post.application.port.out.FollowRepository;
import org.poc.newsfeed.post.application.port.out.PostRepository;
import org.poc.newsfeed.post.application.port.out.TimelineQuery;
import org.poc.newsfeed.post.application.port.out.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PostServiceConfig {

    @Bean
    UserService userService(final UserRepository users) {
        return new UserService(users);
    }

    @Bean
    PostService postService(final PostRepository posts) {
        return new PostService(posts);
    }

    @Bean
    FollowService followService(final UserRepository users, final FollowRepository follows) {
        return new FollowService(users, follows);
    }

    @Bean
    TimelineService timelineService(final TimelineQuery query, final UserRepository users) {
        return new TimelineService(query, users);
    }
}
