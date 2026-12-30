# v1-measure Stage v1 measured: how far a query at read time goes — Design

Risk: low for the product, high for the claims. A knee taken from the wrong requests would publish a wrong number.

- **Touches:** `load/` `.gitignore` `scripts/load.sh` `scripts/seed.sh` `project.env` `observability/` `releases/README.md` `docs/load/README.md` `README.md`

## Approach

### Data ([REQ-MSR-01] [REQ-MSR-02])

| Where | What |
|---|---|
| `load/seed.sql` | `setseed`, then plain SQL. Accounts followed per reader: log-normal, cut at 5,000. Followed accounts are picked so that low ids are popular. User 20,001 is the largest account, users 20,002 to 1,020,001 follow only that one. Users are inserted first, indexes stay on, `VACUUM ANALYZE` at the end, and the id sequences continue after the seeded ids |
| `load/readers.json` | Written by the seed step, not committed: accounts followed per reader, and the probe's author and follower. k6 reads it to group the reads |
| `scripts/seed.sh` | Runs the SQL with `psql` inside the stack's Postgres container and prints the figures |

A trial of this seed on 2026-12-30 without foreign keys took about 20 s and gave an average of 197, a median of 122 and a maximum of 4,013 accounts followed,
4.9 million follows in all, and 755 MB. The database is larger than its 512 MiB of memory, on purpose.

### Traffic and probe ([REQ-MSR-03] [REQ-MSR-04] [REQ-MSR-07])

| Where | What |
|---|---|
| `load/main.js` | One iteration is a post (1 in 23.5) or a read of page one; one read in nine goes on to page two. That gives 25 reads per post with a tenth on page two, at 26 requests per 23.5 iterations |
| `load/lib.js` | Stretches the arrival time unit by that ratio, so the rates of a test stay in requests per second |
| Metric `timeline_duration` | One k6 trend for every read, without tags of its own. Percentiles cannot be added up from tagged parts, so the knee needs this one series |
| Metric `timeline_by_followed` | The same value with the tag `followed` and four values |
| Scenario `freshness` | 5 probes per second, at a constant rate beside every test, read again every 100 ms. Its requests have their own `name` and are left out of the rate |

### Harness ([REQ-MSR-05] [REQ-MSR-06] [REQ-MSR-08])

| Where | What |
|---|---|
| `project.env` | `KNEE_METRIC=timeline_duration`, `FRESH_MS=5000`, `BREAKPOINT_MAX=2000`, `STRESS_STEPS="50 100 200 400 800 1600"`. Without them the harness behaves as today, because the other repos of the series copy it |
| `scripts/load.sh` | The three causes of a knee, which one came first, freshness and the groups in the entry; the stress table reads the same steps as k6 |
| Grafana overview | Panels per [REQ-MSR-08] |

With 5 probes per second, the p99 of one 5 s sample is its slowest probe of 25. That is stricter than p99 over a run, so the entry also gives the p99 of the whole run.

### Runs ([REQ-MSR-09])

On the milestone train, in the maintainer's session, with nothing else on the VM. The stack is seeded again before each run, because runs add posts.

| # | Run | Rate | Answers |
|---|---|---|---|
| 1 | breakpoint | up to 2,000 per second in 10 minutes | The knee and what saturates |
| 2 | stress | the steps above | Latency per step, and per accounts followed |
| 3 | load | 60% of the knee, 3 minutes | Both targets in calm operation |
| 4 | spike | 200, then 2,000, then 200 | Whether it recovers by itself |
| 5 | soak | 60% of the knee, 30 minutes | Whether it stays there while posts are added |

## Trade-offs

**Considered:**

| Option | Gains | Costs | Ops impact (monitoring, debugging, rollback) | Why not |
|---|---|---|---|---|
| **A separate trend for reads, and a probe for freshness** | Both targets are measured directly, from outside the system | Two more metrics in k6 | Two more lines in each entry | — |
| Do nothing: the knee from all requests | No change to the harness | Posts and probes blur the read latency | A knee nobody can explain | It would not measure the target |
| Freshness only from v3 on, since v1 is fresh by design | Less to build now | No baseline, and an untested probe in the stage that depends on it | None | v1 is the cheapest place to prove the probe |
| Data created through the API | Tests the API too | Over 5 million requests before every run | A run would start hours later | The SQL took about 20 s in the trial |
| A seeded dump, restored before each run | Faster than the seed | A file of several hundred MB, and a new one for every schema change | One more artifact to look after | The script is small and readable |
| Rates as in url-shortener | Runs look alike | v1 would fail before the first sample | None | The two systems have different limits anyway |

**Fit:** the measured half of stage v1 · verdict: must.

**Reversibility and future look:** two-way door. Seed, traffic and probe stay the same through v5, so the stages compare. v3 adds the largest account's posts. The journal is
append-only: a wrong number gets a note, never an edit.

## Tests

- `load.sh` with a limit of 1 ms finds a knee in the reads, and with `FRESH_MS=1` one in the freshness.
- `K6_SCALE=0.1` for each of the five tests, into a journal outside the repo, before the real runs.
- The figures of two seeds are equal.

## Rollout / rollback

Scripts, dashboard and documents. The service image does not change.

## Spec and doc impact

- `.specs/domains/releases/`: seed, traffic, probe, knee.
- `docs/load/README.md`: how to seed, the knee's three causes. `releases/README.md`, `README.md`: results.
