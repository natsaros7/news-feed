# v1-measure Stage v1 measured: how far a query at read time goes — Requirements

Status: Proposed (approved 2026-12-31, starts once v1-query-timeline is done)

Tracker: none. Branch `orch/v1-measure/integration`. Size M.

## Why

Verified on main 2026-12-30 (`7a59006`):

- `load/main.js` asks for an unknown path, so its numbers mean nothing yet.
- `scripts/load.sh` finds the knee in the latency of all requests of a run. Here a run mixes reads, posts and probes, and the targets are about two of them: timeline p99 under 300 ms
  and a new post visible within 5 s at p99 (`docs/superpowers/specs/2026-12-30-news-feed-design.md:19-21`).
- The breakpoint test climbs to 20,000 requests per second in 10 minutes. In the trial behind ADR 0004 the database alone gave 570 to 1,102 queries per second, so that
  climb would pass the interesting range in under 20 seconds.
- The prediction to check: Postgres CPU is the first limit, because each read makes about 200 index lookups
  (`docs/superpowers/specs/2026-12-30-news-feed-design.md:274`).

## User story

As the maintainer of a public system-design lab, I want v1's limit and its cause measured, so that v2 and v3 are designed against a number and compared with it.

## Requirements

| ID | Requirement | Acceptance |
|---|---|---|
| [REQ-MSR-01] | **The same data set can be built again.** One script fills the running stack: 20,000 readers who follow 200 accounts on average and 5,000 at most (about 4 million follows), one account with 1 million followers who never read, a few with up to about 10,000, and 500,000 posts. It prints those figures and how many accounts pass 1,000, 5,000 and 10,000 followers | Two runs of `scripts/seed.sh` print the same figures, and one reader follows exactly 5,000 |
| [REQ-MSR-02] | **Seeding cannot destroy other data by accident.** It empties the tables first, so it works only on this repo's compose project and only with `--reset` when the tables hold data | `scripts/seed.sh` on a filled database without the flag exits 1 and changes nothing |
| [REQ-MSR-03] | **Traffic is 25 timeline reads to 1 post.** Readers and authors are picked evenly, and a tenth of the reads ask for page two with the cursor of page one. The rate a test asks for is requests per second | `K6_SCALE=0.1 scripts/load.sh load`: the shares in the summary are within 2 points, achieved and target rate agree within 5% |
| [REQ-MSR-04] | **Freshness is measured from outside.** Beside the traffic, a probe posts as a known author and reads one follower's timeline until the post shows. The time from the 201 to that read is recorded; after 10 s it counts as 10 s | Journal entry shows freshness p50 and p99 and the number of probes |
| [REQ-MSR-05] | **The knee looks at the two targets.** It is the first moment when p99 over all timeline reads passes 300 ms, freshness p99 passes 5 s, or 100 requests have failed. Posts and probes do not count as reads | `scripts/load.sh` with a limit of 1 ms finds a knee and names which of the three it was; with a limit of 60,000 ms it finds none |
| [REQ-MSR-06] | **The tests climb through the range where v1 fails.** The breakpoint's top rate and the stress steps are settings of this repo, written into each journal entry | `project.env`; an entry shows them |
| [REQ-MSR-07] | **Latency is also shown by accounts followed.** Reads are grouped by how many accounts the reader follows: up to 100, up to 500, up to 2,000, more | The entry has p50 and p99 per group |
| [REQ-MSR-08] | **One dashboard shows the two targets and the suspect.** Timeline latency against 300 ms, freshness against 5 s, reads and posts per second, Postgres CPU | The screenshot in the entry shows each of them with data |
| [REQ-MSR-09] | **v1's results are published with what broke first.** Load, stress, breakpoint, spike and soak on the milestone train, from valid runs only, at most 3 attempts each. The predictions of the design are confirmed or corrected | Rows in `releases/README.md`, a "v1: what broke first" section, the v1 row in `README.md` |

## Out of scope

- The largest account posting during a run: in v1 it costs the same as any other post. It starts in v3.
- Tuning Postgres. It runs with its defaults in every stage; if memory turns out to be the limit, that is a finding to discuss before v2.

## Open decisions

- None.
