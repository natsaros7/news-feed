package org.poc.newsfeed.post.adapter.in.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.poc.newsfeed.post.application.FollowService;
import org.poc.newsfeed.post.application.PostService;
import org.poc.newsfeed.post.application.UserService;
import org.poc.newsfeed.post.domain.FollowLimitException;
import org.poc.newsfeed.post.domain.UnknownUserException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest({UserController.class, PostController.class, FollowController.class})
class ApiErrorsTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    UserService users;
    @MockitoBean
    PostService posts;
    @MockitoBean
    FollowService follows;

    private void assertProblem(final MockHttpServletRequestBuilder request, final int status, final String detail)
            throws Exception {
        mvc.perform(request).andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.detail").value(detail))
                .andExpect(jsonPath("$.detail").value(not(containsString("secret"))));
    }

    private static MockHttpServletRequestBuilder json(final String body) {
        return post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void should_answer400_when_bodyUnreadable() throws Exception {
        assertProblem(json("secret"), 400, "The request body is not valid JSON for this request");
    }

    @Test
    void should_answer400_when_idNotNumber() throws Exception {
        assertProblem(delete("/api/posts/secret"), 400, "id must be a valid number");
    }

    @Test
    void should_answer404_when_pathUnknown() throws Exception {
        assertProblem(get("/api/secret"), 404, "Not found");
    }

    @Test
    void should_answer404_when_userUnknown() throws Exception {
        when(users.create(any())).thenThrow(new UnknownUserException());
        assertProblem(json("{\"name\":\"secret\"}"), 404, "User not found");
    }

    @Test
    void should_answer405_when_methodWrong() throws Exception {
        assertProblem(put("/api/users"), 405, "Method Not Allowed");
    }

    @Test
    void should_answer409_when_followLimitReached() throws Exception {
        doThrow(new FollowLimitException()).when(follows).follow(any());
        assertProblem(put("/api/users/1/following/2"), 409, "a user can follow at most 5000 accounts");
    }

    @Test
    void should_answer415_when_bodyNotJson() throws Exception {
        assertProblem(post("/api/users").contentType("text/secret").content("x"), 415, "Unsupported Media Type");
    }

    @Test
    void should_answer500WithoutCause_when_somethingBreaks() throws Exception {
        when(users.create(any())).thenThrow(new IllegalStateException("secret"));
        assertProblem(json("{\"name\":\"a\"}"), 500, "Internal Server Error");
    }
}
