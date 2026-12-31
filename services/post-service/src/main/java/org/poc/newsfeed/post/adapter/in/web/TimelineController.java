package org.poc.newsfeed.post.adapter.in.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import org.poc.newsfeed.post.application.TimelineService;
import org.poc.newsfeed.post.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TimelineController {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record TimelineResponse(List<PostResponse> items, Long nextCursor) {
    }

    private final TimelineService timelines;

    TimelineController(final TimelineService timelines) {
        this.timelines = timelines;
    }

    @GetMapping("/api/users/{id}/timeline")
    TimelineResponse read(@PathVariable final long id, @RequestParam(required = false) final Long cursor,
            @RequestParam(required = false) final Integer limit) {
        final var page = timelines.read(id, PageRequest.of(cursor, limit));
        return new TimelineResponse(page.items().stream().map(PostResponse::of).toList(), page.nextCursor());
    }
}
