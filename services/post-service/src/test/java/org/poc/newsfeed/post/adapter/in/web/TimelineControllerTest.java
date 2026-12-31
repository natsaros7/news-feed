package org.poc.newsfeed.post.adapter.in.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.poc.newsfeed.post.application.TimelineService;
import org.poc.newsfeed.post.domain.PageRequest;
import org.poc.newsfeed.post.domain.Post;
import org.poc.newsfeed.post.domain.PostText;
import org.poc.newsfeed.post.domain.TimelinePage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(TimelineController.class)
class TimelineControllerTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    TimelineService timelines;

    @Test
    void should_returnItemsAndCursor_when_pageFull() throws Exception {
        final var post = new Post(9, 2, new PostText("hi"), Instant.parse("2026-12-31T10:00:00Z"));
        when(timelines.read(7, new PageRequest(900, 1))).thenReturn(new TimelinePage(List.of(post), 9L));

        mvc.perform(get("/api/users/7/timeline?limit=1&cursor=900")).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"items":[{"id":9,"authorId":2,"text":"hi","createdAt":"2026-12-31T10:00:00Z"}],"nextCursor":9}
                        """));
    }

    @Test
    void should_askFor20NewestAndLeaveCursorOut_when_nothingGiven() throws Exception {
        when(timelines.read(7, new PageRequest(Long.MAX_VALUE, 20))).thenReturn(new TimelinePage(List.of(), null));

        mvc.perform(get("/api/users/7/timeline")).andExpect(status().isOk())
                .andExpect(content().string("{\"items\":[]}"));
    }

    @ParameterizedTest
    @CsvSource({
        "limit=0, limit must be 1 to 50",
        "limit=51, limit must be 1 to 50",
        "limit=x, limit must be a valid number",
        "cursor=0, cursor must be a positive number",
        "cursor=-5, cursor must be a positive number",
        "cursor=99999999999999999999, cursor must be a valid number"})
    void should_answer400_when_pagingInputBad(final String query, final String detail) throws Exception {
        mvc.perform(get("/api/users/7/timeline?" + query)).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(detail));
        verifyNoInteractions(timelines);
    }
}
