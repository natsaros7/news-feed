# post-service — Design (as-built)

> Path `services/post-service/`, unreleased, grounded on the branch of story `v1-query-timeline`, 2026-12-31.

## Stack

Java 25, Spring Boot 4.2.0 (webmvc, validation, jdbc, flyway, actuator), Micrometer Prometheus registry, Postgres driver. Tests: JUnit 5,
Testcontainers Postgres, ArchUnit, jqwik (`services/post-service/pom.xml:18-90`). Image: multi-stage, layered jar, Temurin 25 JRE,
non-root (`services/post-service/Dockerfile`).

## Behaviour

Users follow each other and post; a home timeline is one query, run when it is read (ADR 0004). The layers `domain/`, `application/`, `adapter/`, `config/` are described in the design spec (`docs/superpowers/specs/2026-12-30-news-feed-design.md:255-259`)
and enforced by `services/post-service/src/test/java/org/poc/newsfeed/post/ArchitectureTest.java`. Each rule applies from the first class in its layer. The field injection rule may match no fields.

## Public interface

- **HTTP**, through the edge, no login: ids in the path are trusted.

| Request | Answers |
|---|---|
| `POST /api/users` `{name}` | 201 `{id, name}`, 400 |
| `PUT`, `DELETE /api/users/{id}/following/{followeeId}` | 204, 400 for yourself, 404 unknown user, 409 over 5,000 follows (`PUT`) |
| `POST /api/posts` `{authorId, text}` | 201 `{id, authorId, text, createdAt}`, 400, 404 unknown author |
| `DELETE /api/posts/{id}` | 204, also when it is gone |
| `GET /api/users/{id}/timeline?cursor=&limit=` | 200 `{items, nextCursor}`, `nextCursor` only on a full page; 400, 404 unknown user |

  Every error is a ProblemDetail with fixed text, also a 500 (`services/post-service/src/main/java/org/poc/newsfeed/post/adapter/in/web/ApiExceptionHandler.java`).
- **HTTP**, internal: actuator health and Prometheus metrics, inside the compose network only.

## Data

Postgres database `post_service`, owned by this service: `users`, `follows`, `posts`
(`services/post-service/src/main/resources/db/migration/V1__create_users_follows_posts.sql`).

- The post id is the timeline's order and its cursor (ADR 0003).
- `follows` is read by its primary key, `posts` by the index `(author_id, id DESC)`, so a page reads at most `limit` index entries per followed account.
- A follow locks the follower's row with `FOR NO KEY UPDATE`, inserts, then counts. The lock keeps the limit of 5,000 exact.

## Config / ports

Datasource from `SPRING_DATASOURCE_*` (`releases/compose.template.yml:24-27`). Port in [`system/architecture.md`](../../system/architecture.md).
Limits: `releases/compose.template.yml:29-30`.
