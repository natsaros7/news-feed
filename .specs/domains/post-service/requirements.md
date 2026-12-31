# post-service — Requirements (as-built)

What the service does today, with evidence. The use cases came with `features/v1-query-timeline`, which holds the exact rules.

| ID | Capability | Evidence |
|---|---|---|
| [REQ-POST-01] | It reports health with liveness and readiness probes, and is ready only while its database answers | `services/post-service/src/main/resources/application.yml:25-32`, `services/post-service/src/test/java/org/poc/newsfeed/post/PostServiceApplicationIT.java` |
| [REQ-POST-02] | It exports HTTP latency histograms and Tomcat thread gauges for Prometheus, tagged with the application name | `services/post-service/src/main/resources/application.yml:10-24`, `services/post-service/src/test/java/org/poc/newsfeed/post/MetricsIT.java` |
| [REQ-POST-03] | Every error is a ProblemDetail with fixed text that never repeats the input | `services/post-service/src/main/java/org/poc/newsfeed/post/adapter/in/web/ApiExceptionHandler.java`, `services/post-service/src/test/java/org/poc/newsfeed/post/adapter/in/web/ApiErrorsTest.java` |
| [REQ-POST-04] | Users and posts can be created, posts deleted. Text is checked before the database sees it | `services/post-service/src/main/java/org/poc/newsfeed/post/domain/TextRule.java`, `services/post-service/src/test/java/org/poc/newsfeed/post/UserApiIT.java`, `services/post-service/src/test/java/org/poc/newsfeed/post/PostApiIT.java` |
| [REQ-POST-05] | A user follows at most 5,000 accounts, also under concurrent requests | `services/post-service/src/main/java/org/poc/newsfeed/post/application/FollowService.java`, `services/post-service/src/test/java/org/poc/newsfeed/post/FollowApiIT.java` |
| [REQ-POST-06] | The home timeline has the posts of followed accounts, newest first, in pages that lose and repeat nothing | `services/post-service/src/main/java/org/poc/newsfeed/post/adapter/out/persistence/JdbcTimelineQuery.java`, `services/post-service/src/test/java/org/poc/newsfeed/post/adapter/out/persistence/TimelineQueryIT.java` |
