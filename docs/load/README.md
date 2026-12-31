# Load journal

Append-only record of every load run, newest last, written by `scripts/load.sh`. Screenshots are in `img/`. Each run has an id
`<test>-<UTC timestamp>`, the `testid` tag on its k6 metrics.

## How to reproduce

```bash
COMPOSE_PROFILES=observability scripts/stack-up.sh local   # or a train folder; macOS and Colima only
scripts/seed.sh --reset                                    # deletes the database's content; again before every full run
scripts/load.sh breakpoint                                 # or load | stress | spike | soak
K6_SCALE=0.1 JOURNAL=/tmp/check.md scripts/load.sh stress  # short harness check, kept out of this journal
```

The seed is the same every time: 20,000 readers who follow 200 accounts on average and one who follows 5,000, one account with a million
followers, and 500,000 posts. The traffic is 25 timeline reads to 1 post. Beside it, one probe per second posts and reads a follower's
timeline until the post shows; its requests are not part of the rate. `scripts/load-check.sh` checks all of this and also runs in CI.

`load.sh` warms the service up for 30 s before each run, which is not measured. It does not start or stop the stack. Restart it between full runs. One run at a time, with nothing else on the VM.
k6 shares the VM with the stack; the limits of every container are in `releases/compose.template.yml` and in each entry.

## Validity rules

The **knee** is the first of these moments, 20 s or more after the start, and the entry names which one it was. The limits are in `project.env`.

- The p99 of all timeline reads passes 300 ms (`KNEE_METRIC`, `KNEE_STAT`, `KNEE_MS`).
- The p99 of the freshness, from a post's 201 until a follower's timeline shows it, passes 5 s (`FRESH_MS`).
- 100 requests have failed.

A run without a knee is judged over its whole length. Both p99 cover the last 15 s and come from k6's histograms, whose buckets are about
9% wide. The "whole run" figures of an entry come from k6's summary and are exact.

A run is **INVALID** when, up to one 5 s step before the knee:

- k6 dropped iterations, because then the load generator was the limit, or
- the VM's idle CPU fell under 15%, or
- k6 was OOM-killed or stopped with an error (an exit code other than 0, or 99 for a crossed limit).

A run without a knee is also INVALID when k6 dropped any iteration. A run is **UNVERIFIED** when its evidence is missing: no Prometheus, no k6 series or latency
histograms in it, no k6 summary, no VM idle samples, or a run shortened with `K6_SCALE`.

Invalid and unverified runs stay here, marked, and never reach the results table in `releases/README.md`. A wrong number is
corrected by a dated note under its entry, not by an edit.
