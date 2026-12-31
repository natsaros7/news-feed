# post-service — Requirements (as-built)

What the service does today, with evidence. It has no use case yet: those arrive with `features/v1-query-timeline`.

| ID | Capability | Evidence |
|---|---|---|
| [REQ-POST-01] | It reports health with liveness and readiness probes, and is ready only while its database answers | `services/post-service/src/main/resources/application.yml:25-32`, `services/post-service/src/test/java/org/poc/newsfeed/post/PostServiceApplicationIT.java` |
| [REQ-POST-02] | It exports HTTP latency histograms and Tomcat thread gauges for Prometheus, tagged with the application name | `services/post-service/src/main/resources/application.yml:10-24`, `services/post-service/src/test/java/org/poc/newsfeed/post/MetricsIT.java` |
| [REQ-POST-03] | Errors are answered as ProblemDetail | `services/post-service/src/main/resources/application.yml:4-6`, `scripts/smoke.sh:8-10` |
