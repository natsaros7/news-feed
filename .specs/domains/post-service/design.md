# post-service — Design (as-built)

> Path `services/post-service/`, unreleased, grounded on `7a59006` 2026-12-30.

## Stack

Java 25, Spring Boot 4.2.0 (webmvc, validation, jdbc, flyway, actuator), Micrometer Prometheus registry, Postgres driver. Tests: JUnit 5,
Testcontainers Postgres, ArchUnit, jqwik (`services/post-service/pom.xml:18-90`). Image: multi-stage, layered jar, Temurin 25 JRE,
non-root (`services/post-service/Dockerfile`).

## Behaviour

An empty service. The layers `domain/`, `application/`, `adapter/`, `config/` are described in the design spec (`docs/superpowers/specs/2026-12-30-news-feed-design.md:255-259`)
and enforced by `services/post-service/src/test/java/org/poc/newsfeed/post/ArchitectureTest.java`. Each rule applies from the first class in its layer. The field injection rule may match no fields.

## Public interface

- **HTTP**: actuator health and Prometheus metrics, inside the compose network only.

## Data

Postgres database `post_service`, owned by this service. No table yet.

## Config / ports

Datasource from `SPRING_DATASOURCE_*` (`releases/compose.template.yml:24-27`). Port in [`system/architecture.md`](../../system/architecture.md).
Limits: `releases/compose.template.yml:29-30`.
