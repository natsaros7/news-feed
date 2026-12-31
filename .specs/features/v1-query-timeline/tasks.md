# v1-query-timeline Stage v1: the timeline is queried when it is read — Tasks

## ▶ Resume here

- **Goal:** a stack that creates users, follows and posts, and serves correct timelines from one query.
- **Before task 1:** the maintainer has approved this spec.
- **Gates:** S1 spec lint, G1 build, G3 stack smoke.

Built in the maintainer's session instead of the factory (Nikos, 2026-12-31). `gates.py` was not run, because Docker was off on the Mac.
Spec lint ran on the Mac; build and verify, stack smoke and observability ran in CI run 52964624785, all at `055e571`, on `feat/v1-query-timeline`.

Deploy impact: none. The next train carries the new smoke test with its first real image.

- [x] 1 **Architecture rules per layer.** By hand, outside the factory (guarded path). `ArchitectureTest` takes over the rate limiter's form: each rule applies from the first class in its layer, so later tasks never edit it. Gate: S1, G1 · after: none — [REQ-FEED-07]
- [x] 2 **Domain records.** `UserName`, `PostText`, `Follow`, `PageRequest`, `TimelinePage`, `User`, `Post` with unit tests. Gate: S1, G1 · after: 1 — [REQ-FEED-01] [REQ-FEED-05] [REQ-FEED-08] [REQ-FEED-09]
- [x] 3 **Schema, users and posts.** Migration, `UserRepository`, `PostRepository`, their services and controllers, `ApiExceptionHandler`. Gate: S1, G1 · after: 2 — [REQ-FEED-01] [REQ-FEED-04] [REQ-FEED-05] [REQ-FEED-12]
- [x] 4 **Follows and their limit.** `FollowRepository`, `FollowService`, controller, the many-threads test. Gate: S1, G1 · after: 3 — [REQ-FEED-02] [REQ-FEED-03]
- [x] 5 **Timeline.** `TimelineQuery`, `TimelineService`, controller, the property tests and the plan test. Gate: S1, G1 · after: 4 — [REQ-FEED-06] [REQ-FEED-07] [REQ-FEED-08] [REQ-FEED-09] [REQ-FEED-10] [REQ-FEED-11]
- [x] 6 **Smoke test.** By hand (Decision: D-SETUP-6). Every step of the requirement, above the closed-path checks. Gate: S1, G1, G3 · after: 5 — [REQ-FEED-13]
- [x] 7 **Gate green.** Every gate exits 0 on the story branch, in CI for those that need containers · after: 6 — [REQ-FEED-07] [REQ-FEED-13]
- [x] 8 **Spec and README sync.** post-service domain pages, architecture, flows; README status and API examples · after: 7 — [REQ-FEED-07] [REQ-FEED-12]
- [x] 9 **Story PR.** `### Behaviour`, `### Where to look`, `### Gates`, `### Review` blocks and the `Deploy impact:` line above · after: 8 — [REQ-FEED-07] [REQ-FEED-08]
