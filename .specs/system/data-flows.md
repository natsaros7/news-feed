# news-feed — Data Flows and Drift Register

Grounded on the branch of story `v1-query-timeline`, 2026-12-31.

## 1. Read a home timeline (stage v1)

Evidence: `edge/nginx.conf:19-30`, `services/post-service/src/main/java/org/poc/newsfeed/post/application/TimelineService.java`.

```mermaid
sequenceDiagram
  participant C as client
  participant E as edge (nginx)
  participant P as post-service
  participant DB as Postgres
  C->>E: GET /api/users/7/timeline?limit=20
  Note over E: /internal and /actuator end here with 404
  E->>P: proxy (keepalive)
  P->>DB: newest 20 ids per followed account, merged, with bodies
  alt at least one post
    P-->>C: 200, nextCursor only if there are 20
  else none
    P->>DB: does user 7 exist?
    P-->>C: 200 without items, or 404
  end
```

Every write is one request and one transaction, so a post is in its followers' timelines from the next read on.

## 2. Release

Every step is run by an admin; workflows only build (ADR 0002). Evidence: `scripts/release.sh:3-5`, `.github/workflows/release.yml`.

```mermaid
sequenceDiagram
  participant N as maintainer
  participant S as scripts/release.sh
  participant GH as GitHub
  participant W as release.yml
  participant R as GHCR
  N->>S: pr
  S->>GH: version pull request (release-please)
  N->>GH: merge
  N->>S: tag
  S->>GH: tag and GitHub release per service
  GH->>W: tag pushed
  W->>R: image, refused if the version exists
  N->>S: train
  S->>GH: train pull request, images pinned by digest
  GH->>GH: CI starts that train and smoke-tests it
```

## Drift Register

Where docs, code and the people you asked disagree. Severity: 🔴 material (fix or decide) · 🟡 doc staleness · 🟢 informational.
Resolved rows stay, marked **RESOLVED YYYY-MM-DD**.

| # | Sev | Drift | Ground truth | Source to fix | Logged |
|---|---|---|---|---|---|
| D1 | 🟡 | Hazard: a train pins the service images by digest, but its Postgres and nginx are mutable tags, so an old stage is not fully frozen | `releases/compose.template.yml:6,44`, `scripts/cut-train.sh` | Pin both by digest when the first train is cut, or accept it in ADR 0001 | 2026-12-30 |
| D2 | 🟡 | Hazard: the smoke test reads no stage, so a later version of it can fail an older train | `scripts/smoke.sh`, `scripts/stack-up.sh` | The v2 stage spec | 2026-12-30 |
