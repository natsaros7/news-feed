# news-feed — Architecture

> Grounded on the branch of story `v1-query-timeline`, 2026-12-31. Authority: ADRs in [`docs/adr/`](../../docs/adr/), then the design spec
> [`docs/superpowers/specs/2026-12-30-news-feed-design.md`](../../docs/superpowers/specs/2026-12-30-news-feed-design.md). Where this summarises, the source wins.

## Overview

A public system-design lab: a news feed grown in measured stages, from a query at read time to fan-out on write and a mix of both
(`docs/superpowers/specs/2026-12-30-news-feed-design.md:261-270`). Built so far: stage v1, one Spring Boot service on Postgres that queries the timeline on every read, behind an nginx edge, run with
Docker Compose.

## Domain map

| Domain | Kind | Responsibility | Spec |
|---|---|---|---|
| post-service | deployable | Owns users, follows and posts (from v1); in v1 and v2 it also serves the home timeline | [`domains/post-service/`](../domains/post-service/design.md) |
| edge | config only (nginx) | The public URL surface: what is routed and what is closed | [`domains/edge/`](../domains/edge/design.md) |
| releases | delivery and measurement | Trains, compose stack, observability, load suite, scripts, CI | [`domains/releases/`](../domains/releases/design.md) |

Planned, not domains yet: `timeline-service` and `contracts` (v3, `docs/superpowers/specs/2026-12-30-news-feed-design.md:110-115`).
Repo-wide build files belong to no domain: `pom.xml`, `.mvn/`, `mvnw`, `.sdkmanrc`, `project.env`.

## Master diagram (protocols, no ports)

```mermaid
flowchart LR
  client([client]) -- HTTP --> edge["edge (nginx)"]
  edge -- "HTTP/1.1 keepalive" --> post["post-service"]
  post -- "SQL (JDBC)" --> pg[("Postgres")]
  subgraph obs["compose profile: observability"]
    prom[Prometheus] --> graf[Grafana]
    pgexp[postgres-exporter]
    cadv[cAdvisor]
  end
  prom -. "HTTP scrape" .-> post
  prom -. "HTTP scrape" .-> pgexp
  prom -. "HTTP scrape" .-> cadv
  pgexp -. SQL .-> pg
  k6["k6 (load suite)"] -- HTTP --> edge
  k6 -. "Prometheus remote write" .-> prom
```

## Component registry (ports and endpoints live here only)

| Component | Path | Stack | Key deps | Ports / endpoints |
|---|---|---|---|---|
| post-service 0.0.0 (unreleased) | `services/post-service/` | Java 25, Spring Boot 4.2 (webmvc, validation, jdbc, flyway, actuator), Micrometer Prometheus | Postgres | 8080 in the compose network; `/api/users`, `/api/posts`; `/actuator/health`, `/actuator/prometheus` |
| edge | `edge/nginx.conf`, copied per train | nginx 1.31 alpine-slim | post-service | listens 80; published 127.0.0.1:8081 (`project.env:4`) |
| postgres | `releases/compose.template.yml` | Postgres 19.0 | volume `pgdata` | 5432 in the compose network; database `post_service` |
| prometheus | `observability/prometheus.yml` | Prometheus 3 | post-service, postgres-exporter, cadvisor | 127.0.0.1:9091 |
| grafana | `observability/grafana/` | Grafana 13, anonymous viewer | prometheus | 127.0.0.1:3001; dashboards `overview`, `jvm`, `k6`, `postgres` |
| postgres-exporter | `releases/compose.template.yml` | postgres-exporter 0.21 | postgres | 9187 in the compose network |
| cadvisor | `releases/compose.template.yml` | cAdvisor (digest-pinned) | Docker host | 8080 in the compose network |
| k6 | `load/`, run by `scripts/load.sh` | k6 2.4 in Docker | edge, prometheus | joins the compose network |
