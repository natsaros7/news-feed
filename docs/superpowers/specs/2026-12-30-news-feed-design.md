# News feed POC: design

Date: 2026-12-30 · Status: approved 2026-12-30 · Owner: Nikos Atsaros

## 1. Intent

The second public system-design POC on github.com/natsaros7, after
[url-shortener](https://github.com/natsaros7/url-shortener). Same method: take a classic interview problem, build it simply,
grow it in measured stages. The three jobs are equal: showcase, learn, practise.

The question this system asks: **when a user posts, do you do the work now, for every follower, or later, when each follower
reads?** The stages build both answers, measure where each one fails, and end with the mix that large feeds use.

## 2. Goals, non-goals, anti-goals

**Goals**
- Users follow users, write short text posts, delete a post, and read a home timeline: posts of the accounts they follow, newest first, in pages.
- Read-heavy: 25 timeline reads for every post.
- Two pass/fail targets, the same in every stage:
  - **Latency:** timeline p99 < 300 ms.
  - **Freshness:** a new post is in its followers' timelines within 5 s at p99.
- A post is never lost once the API answered 201. Timelines may be lost, because they can be rebuilt.
- Every stage is a release train with a k6 result next to it, and records what broke first and why.
- The first POC in the series with events: Kafka, a transactional outbox and a versioned contracts module.

**Non-goals**
- Authentication, a UI, notifications, comments, reposts, editing a post, private accounts.
- Photos. Direct upload to object storage and a CDN are drawn in the paper stage, not built.
- Sharding, multi-region, Kubernetes: argued on paper.

**Anti-goals** (failure even if it works)
- A slow v1 built to lose. Each stage gets its best honest implementation.
- Numbers that were not measured, or a claim that ranking is "better" with no real users to judge it.
- Any client-specific name, host, package root or ticket from work.
- A stack over about 4 GB of container memory, observability included and k6 excluded.

## 3. Constraints

- Public repo `natsaros7/news-feed`; base package `org.poc.newsfeed`.
- Same baseline as url-shortener: Java 25, Spring Boot 4.2, Maven wrapper, Postgres, nginx edge, Docker Compose, k6, Prometheus, Grafana.
- One laptop VM (10 CPU / 18 GiB) shared with the other POCs. Load runs go one at a time, with nothing else running.
- Conventional Commits; scopes `contracts`, `post-service`, `timeline-service`, `edge`, `releases`, `build`.

### Scale: the reference system and the lab

The reference system sets the ratios. The lab keeps the per-user ones at a size that fits a laptop, and gets as close as it can on the largest account.

| | Reference system | Lab |
|---|---|---|
| Users who read | 50 million daily | 20,000 |
| Accounts followed per user | 200 on average, 5,000 at most | 200 on average, 5,000 at most (about 4 million follow rows) |
| Largest account | 10 million followers | 1 million followers: 1 million extra users who follow only this account and never read |
| Other large accounts | about 1,000 with over 1 million | a few with up to about 10,000 |
| Posts already stored | 20 million a day | 500,000 |
| Timeline reads to posts | 25 to 1 | 25 to 1 |
| Timeline reads per second | 6,000 average, 20,000 peak | ramped until a target fails |
| Timeline entries written per post | about 200 on average | about 200 on average |

Two consequences drive the design:

- At R timeline reads per second there are R/25 posts per second, and writing each post into about 200 timelines costs 8R
  timeline writes per second. For the reference average, that is about 46,000 writes per second.
- One post by the largest account costs as much fan-out as 50,000 average posts, or 5,000 in the lab. With only the 20,000 readers
  as followers it would be at most 100, too few to show the problem. That is why the lab adds the 1 million non-reading followers.

## 4. Approaches considered

### How the timeline is produced

| Approach | Trade-off | Verdict |
|---|---|---|
| Query at read time | Nothing to keep in sync and always fresh. Every read merges the posts of about 200 accounts | v1, the baseline |
| Cache the query result per user | Small change. A timeline is read by one user only, so a short expiry gives few hits and a long one breaks freshness | v2, to measure that limit |
| Write each post into every follower's timeline | Reads become one lookup. Cost moves to the write side and grows with the author's followers | v3 |
| Mix: write for normal accounts, merge at read time for very large ones | Bounded cost on both sides, for two code paths | **v4, the target design** |

### How the system is split

| Approach | Trade-off | Verdict |
|---|---|---|
| Three services: posts, fan-out worker, timeline reads | Each scales alone, but the worker and the reader are two services sharing one timeline store | Rejected: a shared store couples their releases |
| **Two services: `post-service` and `timeline-service`, the second run as two containers (reader and fan-out worker) from one image** | One owner per data store, and the two roles still get separate CPU budgets and scale apart. One image means they release together | **Recommended** |
| One service for everything | Simplest. A burst of fan-out writes competes with reads in the same process | Used for v1 and v2, where there is no fan-out |

### How the fan-out worker learns the followers

| Approach | Trade-off | Verdict |
|---|---|---|
| Copy the follow graph into `timeline-service` through events | No call at fan-out time. Four million rows stored twice, and the first copy must be loaded in bulk | Rejected; reopen if follower reads load `post-service` measurably |
| **Page through followers with an internal call to `post-service`** | The graph has one owner. If `post-service` is down, fan-out waits in Kafka and nothing is lost | **Recommended** |

## 5. Architecture

### 5.1 Final shape (v5)

```mermaid
flowchart LR
    client([client]) --> edge["edge (nginx)"]
    edge -->|"users, follows, posts, likes"| post["post-service"]
    edge -->|"home timeline"| api["timeline-service<br/>reader"]
    post --> pg[("Postgres<br/>users, follows, posts, outbox")]
    post -->|"outbox relay"| kafka[["Kafka<br/>post, follow and like events"]]
    kafka --> worker["timeline-service<br/>fan-out worker"]
    worker -->|"followers, 1,000 per page"| post
    worker -->|"add post id"| redis[("Redis<br/>timelines, post bodies")]
    api -->|"newest ids, then bodies"| redis
    api -.->|"rebuild, older pages,<br/>missing bodies"| post
```

| Component | Owns | Talks to | From |
|---|---|---|---|
| `edge` | nginx config: public paths. `/internal` and `/actuator` answer 404 | both services | v1 |
| `post-service` | Postgres: users, follows, posts, likes, outbox. The source of truth | publishes events to Kafka | v1 |
| `timeline-service` | Redis: timelines and post bodies. All of it can be rebuilt | consumes events; calls `post-service` | v3 |
| `contracts` | Protobuf events and topic names; a plain jar | nothing | v3 |

What runs in each stage:

| | v1 | v2 | v3 | v4 | v5 |
|---|---|---|---|---|---|
| `post-service` serves the public timeline | yes | yes | no | no | no |
| Redis | | result cache | timelines | timelines | timelines |
| Kafka, outbox, `contracts` | | | yes | yes | yes |
| `timeline-service` | | | yes | yes | yes |
| Very large accounts merged at read time | | | | yes | yes |
| Likes and ranked order | | | | | yes |

### 5.2 Data

```mermaid
erDiagram
    USERS ||--o{ FOLLOWS : "follower"
    USERS ||--o{ FOLLOWS : "followee"
    USERS ||--o{ POSTS : "writes"
    USERS {
        bigint id PK
        text name
        int follower_count
    }
    FOLLOWS {
        bigint follower_id PK
        bigint followee_id PK
        timestamptz created_at
    }
    POSTS {
        bigint id PK
        bigint author_id FK
        text body
        timestamptz created_at
    }
    OUTBOX {
        bigint id PK
        text topic
        bytea payload
    }
```

- `follows` has a second index on `(followee_id, follower_id)`: followers of an account are paged, accounts followed are capped at 5,000.
- **The post id is the timeline order.** Ids come from a Postgres sequence, so newest first means highest id first. An id is
  unique, so a page cursor is one number with no ties, and it is also the score and the member in Redis. Two posts written
  at the same instant may show in either order. Ids are guessable, the same trade-off url-shortener documents.
- **Timelines hold post ids, not bodies.** One stored body serves all followers, and a deleted post vanishes from every
  timeline by removing that one body.
- A Redis timeline keeps the newest 200 ids (10 pages). Older pages use the v1 query. The cap is configuration.

### 5.3 API

| Method | Path | Result |
|---|---|---|
| POST | `/api/users` `{name}` | 201 `{id, name}` |
| PUT, DELETE | `/api/users/{id}/following/{followeeId}` | 204, repeatable; 400 for following yourself; 404 unknown user; 409 over 5,000 |
| POST | `/api/posts` `{authorId, text}` | 201 `{id, authorId, text, createdAt}`; 400 when text is empty or over 500 characters; 404 unknown author |
| DELETE | `/api/posts/{id}` | 204, repeatable |
| GET | `/api/users/{id}/timeline?limit=20&cursor=…` | 200 `{items[], nextCursor}`; limit at most 50; 404 unknown user |
| PUT, DELETE | `/api/posts/{id}/likes/{userId}` (v5) | 204, repeatable |
| GET | `…/timeline?order=ranked` (v5) | as above; the default stays newest first |

- Paths and payloads do not change between stages. Errors are ProblemDetail.
- There is no login: ids in the path are trusted, and the README says so.
- A page may hold fewer items than `limit` when posts were deleted. Only an absent `nextCursor` means the end.
- A client that retries a timed-out POST can create the post twice. This is a documented gap.

Internal calls, from v3: followers of an account by page, posts by ids, and a user's timeline by query (rebuild and older pages).

### 5.4 Writing a post (v3)

```mermaid
sequenceDiagram
    actor Author
    participant P as post-service
    participant DB as Postgres
    participant K as Kafka
    participant W as fan-out worker
    participant R as Redis
    Author->>P: POST /api/posts
    P->>DB: one transaction: post + outbox row
    P-->>Author: 201
    P->>K: relay publishes PostCreated, then deletes the row
    K->>W: PostCreated
    W->>R: store the post body
    loop each page of 1,000 followers
        W->>P: next page of followers
        W->>R: add the id to each existing timeline, trim to 200
    end
    W->>K: commit the offset
```

- **At-least-once is enough, in any order.** Adding the same id to a sorted set twice changes nothing, so a redelivered event needs no
  deduplication table.
- **A deleted post stays deleted.** `PostDeleted` overwrites the body with a "deleted" marker, and every other write of a body, by the worker or the
  reader, applies only if the key is absent. A late, reordered or replayed `PostCreated` therefore cannot bring the post back. The marker
  outlives stored bodies and the retention of the topics.
- Post events are keyed by author, so a large account's posts hold up one partition, not all of them.
- **Only existing timelines are written.** A timeline expires after 7 days without a read, so an inactive user costs a check, not storage.
- An event that keeps failing goes to a dead-letter topic and raises a metric. A script replays it.
- **Follow and unfollow drop that user's timeline**, and the next read rebuilds it. This one mechanism covers new posts to show and
  old ones to hide. A fan-out that read the follower page just before an unfollow can still add one stray post. This is a documented limit.

### 5.5 Reading a timeline (v3)

```mermaid
sequenceDiagram
    actor Reader
    participant T as timeline reader
    participant R as Redis
    participant P as post-service
    Reader->>T: GET timeline
    T->>R: newest 20 ids
    alt timeline exists and is complete
        R-->>T: ids
    else missing
        T->>R: mark it "building" with a token
        T->>P: newest 200 by query
        T->>R: store and mark complete if the token is there
    end
    T->>R: bodies for the ids
    T->>P: bodies missing in Redis, then store them
    T-->>Reader: 200, items and nextCursor
```

The "building" mark must be written **before** the query. The worker then sees a timeline and adds new posts to it while the query
runs, so a post created during a rebuild is not lost. (A post committed before the query is in its result.) If a follow change drops the timeline meanwhile, the token is gone and
the stale result is not stored. A reader that meets a "building" mark answers from the query. An integration test forces each
of these interleavings.

### 5.6 When a part fails (v3 on)

| Down | What users see |
|---|---|
| Kafka or the fan-out worker | Posts are accepted and wait in the outbox or in Kafka. Timelines are readable but stale |
| Redis | Reads fall back to the v1 query behind a concurrency limit, with 503 over it, so Postgres survives |
| `post-service` | Timelines already in Redis are readable. Posting and rebuilds fail |
| Postgres | As for `post-service` |

### 5.7 Inside each service

As in url-shortener: `domain` (no framework), `application` (use cases and ports), `adapter/in/{web,messaging}`,
`adapter/out/{persistence,messaging,cache,http}`, `config`. Commands run in one transaction at the use case. Cached reads open no
transaction, and Redis stays out of readiness, as decided there in ADR 0005.

## 6. Stages (release trains)

| Train | Stage | Built | Measured | Interview point |
|---|---|---|---|---|
| v1 | Query at read time | `post-service`: users, follows, posts, timeline by one indexed query (newest 20 per followed account, merged) | Reads per second until a target fails; Postgres CPU; cost by accounts followed | Why reading 200 accounts per request does not scale |
| v2 | Cached timelines | Redis in front of the query: first page per user, with an expiry; fails open | Hit ratio, latency and staleness at 5 s and 60 s expiry | A cache helps shared keys. A home timeline is not shared |
| v3 | Fan-out on write | `contracts`, outbox, Kafka, `timeline-service` as reader and worker | Reads per second against v2; post-to-visible time; consumer lag; both again while the 1-million-follower account posts; reads with `post-service` stopped | Pay at write time because reads are 25 times more frequent |
| v4 | Mixed fan-out | Accounts over a follower threshold are not fanned out; readers merge their recent posts | Freshness with the same account posting; read cost of the merge; three thresholds compared | The very large account problem, with a threshold chosen from data |
| v5 | Ranking | Likes, ranked order next to newest first | Added latency and CPU of ranking against v4 | Candidates first, then scoring; stable pages in a changing order |
| Paper | Beyond one machine | README section and diagram: sharding posts by author and timelines by reader, a standby region with a 30 minute recovery, photo upload and CDN, erasing a user's data | n/a | "And at 50 million users?" |

**Predictions, to be proven or corrected by the runs.** They are not results.

- v1: Postgres CPU saturates first, since each read runs about 200 index lookups.
- v2: with 20,000 users read evenly at 1,000 reads per second, each timeline is read every 20 s. A 5 s expiry then gives about 20% hits. A 60 s
  expiry gives about 75%, but breaks the freshness target.
- v3: reads get cheap. One post by the largest account takes 1,000 follower pages and 1 million timeline checks. Freshness fails first, for that post and
  for the posts queued behind it on the same partition. If the worker finishes inside 5 s, the README says so and v4 is argued from the cost per post instead.
- v4: Redis CPU or the reader's memory is next.

If a run contradicts a prediction, the next stage is reconsidered before it is specified.

### v4: rules for very large accounts

```mermaid
flowchart LR
    ev["PostCreated"] --> big{"author over<br/>the threshold?"}
    big -->|no| fan["add to each follower's timeline"]
    big -->|yes| recent["add to the author's recent list<br/>(one write)"]
    fan --> merge["reader: merge by id,<br/>drop duplicates, newest 20"]
    recent --> merge
```

- `post-service` decides in the transaction that stores the post, from `follower_count`, and the event carries the decision.
- An account that crosses the threshold stays large. Going back would hide the posts that were never fanned out.
- A rebuild also stores the ids of the accounts the reader follows, beside the timeline and under the same token, and a follow change drops both. This is not the
  graph copy rejected in section 4: it exists only for active readers and expires with the timeline.
- The reader matches those ids against the set of large accounts on every read, inside Redis, so a crossing shows at once. Duplicates around the crossing drop out because ids are unique.

### v5: rules for ranking

- Ranking is a pure function in `timeline-service`'s domain, not a service of its own. It scores the newest 200 candidates by age, likes and how often the reader liked that author.
- The first ranked page stores its order for 10 minutes and the cursor points into that order, so likes arriving between pages cause no repeats or gaps.

## 7. Load test

- **Data** is seeded by a deterministic SQL script, not through the API: 20,000 readers, about 4 million follows with a power-law spread of followers, the 1 million extra followers of the largest account, 500,000 posts. The script prints how many accounts exceed each v4 threshold.
- **Traffic** (k6, open arrival rate): 25 timeline reads to 1 post, readers and authors picked evenly. A tenth of the reads ask for page two.
- **Freshness probe:** a scenario posts as a known author, polls one follower's timeline, and records the time until the post shows.
- **Large-account scenario** (v3 on): the largest account posts at a fixed interval during steady load.
- **Suite:** `load`, `stress`, `breakpoint`, `spike`, `soak`, with url-shortener's journal and validity rules. The knee is the first moment p99 passes 300 ms, freshness p99 passes 5 s, or 100 requests have failed.
- From v3, every timeline is read once before measuring, so a run does not measure rebuilds. This needs all 20,000 timelines to fit in Redis, so its compact encoding for
  small sorted sets must be raised from the default 128 entries to over 200. A trial measured about 370 MB for 20,000 timelines without
  it and about 42 MB with it. Each run's entry records evictions, and a run with evictions is invalid.

Fixed limits, so stages compare:

| Container | CPU | Memory | From |
|---|---|---|---|
| Postgres | 1 | 512 MiB | v1 |
| `post-service` | 2 | 512 MiB | v1 |
| edge | 1 | 64 MiB | v1 |
| Redis | 1 | 256 MiB | v2 |
| Kafka (one broker, KRaft) | 1 | 640 MiB | v3 |
| `timeline-service` reader | 2 | 512 MiB | v3 |
| `timeline-service` worker | 1 | 512 MiB | v3 |
| Observability profile, as in url-shortener | not limited | 1,088 MiB | v1 |
| **Total at v3** | 9 | **4,096 MiB** | |

The total is at the limit, so nothing else joins it: consumer lag and Redis figures come from the services' own metrics and cAdvisor, with no extra exporters.

The 9 CPUs plus k6 exceed the VM's 10 if all peak together. The rule that voids a run when VM idle falls under 15% catches that, and the journal then says the VM was the limit.

## 8. Repository, releases and the shared skeleton

Layout, per-component versions, immutable images, trains and `releases/README.md` follow url-shortener
([ADR 0001](https://github.com/natsaros7/url-shortener/blob/main/docs/adr/0001-monorepo-with-release-trains.md)).

**The skeleton comes first and has no domain code**, because the RAG and rate limiter repos copy it: parent pom with all quality rules, a bare service that starts and
reports health, its Dockerfile, the edge, compose template, observability, load harness, stack scripts, CI, and the
README, ADR and `CLAUDE.md` with its `## Gates`. Architecture rules that need classes to check are listed as disabled with the reason, and switch on with the first
domain class. The names to change sit in one documented place.

Changes from url-shortener:

- **Own ports.** Factory runs and gates of several repos share one VM, so each repo has its own defaults, overridable by environment:

  | | edge | Grafana | Prometheus |
  |---|---|---|---|
  | url-shortener | 8080 | 3000 | 9090 |
  | news-feed | 8081 | 3001 | 9091 |
  | rag | 8082 | 3002 | 9092 |
  | rate-limiter | 8083 | 3003 | 9093 |

- **No workflow opens a pull request.** The new repos forbid it, a check Specter's onboarding enforces.

  | Option | Trade-off | Verdict |
  |---|---|---|
  | Allow Actions to open PRs, as url-shortener does | Automatic. Weakens the setting, fails the onboarding check, and those PRs start with no CI run | Rejected |
  | A second GitHub App for releases | Automatic with real CI. One more app and a private key stored in a public repo's secrets | Rejected for now |
  | **`scripts/release-pr.sh`, run by the agent at a release** | Uses the login already on the Mac, stores no secret, and CI runs normally. Releases are not automatic | **Recommended** |

  The script runs release-please to open the release PR. After its merge, CI creates the tag and pushes the image, which needs no such permission.
  The script then cuts the train and opens its PR, where CI starts the train and runs the smoke test.

**Contracts** arrive with their first consumer in v3: Protobuf, `buf lint` and `buf breaking` against the last released tag, a script that builds the pinned version from its
tag, and services that accept released versions only. The bump of `contracts.version` in each service is part of the release script.

## 9. Quality gates

| Gate | Command | From |
|---|---|---|
| Build, unit and integration tests, ArchUnit, 85% line coverage per module | `TZ=UTC ./mvnw -B -ntp clean verify` | skeleton |
| Stack smoke | `scripts/stack-up.sh local`, `scripts/smoke.sh`, `scripts/stack-down.sh`, keeping the smoke's exit status | skeleton |
| Observability | the same with the observability profile and `scripts/obs-check.sh` | skeleton |
| Spec lint | `python3 .specs/kit/scripts/spec_lint.py --cites` | Specter install |
| Contracts | `buf lint`, `buf breaking` | v3 |

- A failing test comes first; names are `should_doX_when_Y`. Postgres, Redis and Kafka run in Testcontainers, never as substitutes.
- Property tests check that merging and paging lose nothing and repeat nothing. The rule to prove: for any posts and follows, the v3 and v4 timelines equal the v1 query.
- Forced redelivery and the rebuild interleavings of 5.5 are integration tests.
- Trace ids cross HTTP and Kafka from v3, the first stage with a second service, and appear in the logs. A trace viewer is a separate compose profile, never up during a load run.

## 10. How it gets built

1. This design is approved, then the skeleton is built and handed to the other two repos.
2. Specter 0.18.0 is installed, and each stage becomes one feature with its own spec, approved before its code, at a 10 USD factory limit per story.
3. Each stage is built, released, measured, and closed with "what broke first".

Decisions that get an ADR, in the stage that makes them:

| Stage | ADR |
|---|---|
| Skeleton | Monorepo and trains (refers to url-shortener's); release PRs opened by a script |
| v1 | Post id as timeline order and cursor; the timeline query and its rejected forms |
| v2 | What a result cache can and cannot do under a 5 s freshness target |
| v3 | Ids only in timelines; Kafka with a polled outbox against change data capture and a plain queue; one timeline service in two roles; followers read by call; the rebuild protocol |
| v4 | Mixed fan-out and its threshold |
| v5 | Ranking in process, with a stored order for paging |

## 11. Calls made in the draft, approved with it

1. Two services, with the reader and the fan-out worker as two containers of one, not three services.
2. v2 stays although its cache is expected to disappoint. Its measured limit is the argument for v3.
3. Deleting a post is in scope. It is cheap here and shows why timelines hold ids.
4. Photos are on paper only.
5. Release PRs are opened by a script, not by Actions.
6. The largest lab account gets 1 million followers who never read, because a smaller one cannot show the large-account problem.
7. The knee is p99 over 300 ms or freshness over 5 s, not url-shortener's p95 over 50 ms, so numbers do not compare across the two repos.

## 12. Left to the builder

- Exact k6 rates, VU counts and ramps; the seed's power-law exponent.
- Redis key names, eviction policy, and the expiry of bodies and markers within the rules of 5.4. Losing any key must be safe.
- Outbox polling interval, Kafka partition count (default 3), retry counts and call timeouts.
- The three thresholds compared in v4 and the ranking weights in v5, set in those stages' specs.
