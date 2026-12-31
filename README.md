# news-feed

A system-design lab: a news feed that grows in measured stages, from a query at read time to fan-out on write and a mix of both.
Each stage is a release train with a load-test result next to it, and records what broke first and why.
It follows [url-shortener](https://github.com/natsaros7/url-shortener), the first system in the series.

**Status:** stage v1. Users follow each other, post, and read a home timeline that one query builds on every read. Its load test comes next.

## Architecture

```mermaid
flowchart LR
    client([client]) -->|":8081"| edge["edge (nginx)"]
    edge --> post["post-service<br/>(Spring Boot)"]
    post --> pg[("Postgres")]
    subgraph obs["profile: observability"]
        prom[Prometheus] --> graf[Grafana]
        pgexp["postgres-exporter"]
        cadv[cAdvisor]
    end
    prom -.->|scrapes| post
    prom -.->|scrapes| pgexp
    pgexp -.-> pg
    prom -.->|"container CPU, memory"| cadv
    k6["k6 (load suite)"] -.->|remote write| prom
```

`/internal` and `/actuator` are closed at the edge. Every port is bound to `127.0.0.1`.

## Stages

| Stage | Theme | Result |
|---|---|---|
| v1 | Query at read time | built, not measured yet |
| v2 | Cached timelines | planned |
| v3 | Fan-out on write, over Kafka | planned |
| v4 | Mixed fan-out for very large accounts | planned |
| v5 | Ranking | planned |

## Run it

Needs Docker. `local` builds the service from the working tree.

```bash
scripts/stack-up.sh local
scripts/smoke.sh
scripts/stack-down.sh        # volumes are kept
```

With `COMPOSE_PROFILES=observability` set, `stack-up.sh` also starts Grafana on http://localhost:3001. Ports are in [`project.env`](project.env).

## Try the API

There is no login: the service trusts the ids in the path. Do not put it on a public network.

```bash
api=http://localhost:8081/api
json='Content-Type: application/json'
curl -H "$json" -d '{"name":"Ada"}'   $api/users        # {"id":1,"name":"Ada"}
curl -H "$json" -d '{"name":"Grace"}' $api/users        # {"id":2,"name":"Grace"}
curl -X PUT $api/users/1/following/2                    # Ada follows Grace
curl -H "$json" -d '{"authorId":2,"text":"hello"}' $api/posts
curl "$api/users/1/timeline?limit=20"                   # newest first
```

A full page has a `nextCursor`; send it as `cursor` to get the next page.
Why the query looks the way it does is in [ADR 0004](docs/adr/0004-timeline-query-per-followed-account.md).

## Build and test

Java 25 comes from [`.sdkmanrc`](.sdkmanrc) (`sdk env install`). Docker must be running for the Testcontainers tests.

```bash
TZ=UTC ./mvnw -B -ntp clean verify
```

## Project structure

```
project.env              name, ports and load limit of this repo
services/post-service/   the service: Spring Boot, Dockerfile
edge/                    nginx config
releases/                compose template, one folder per train, results
observability/           Prometheus and Grafana provisioning
load/                    k6: lib.js is the harness, main.js the traffic
scripts/                 stack, smoke, load and release scripts
docs/adr/                architecture decisions
docs/load/               load journal and its validity rules
docs/skeleton.md         how to start another system from this skeleton
```

## License

[MIT](LICENSE)
