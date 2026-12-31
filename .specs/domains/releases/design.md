# releases — Design (as-built)

> Paths `releases/`, `scripts/`, `load/`, `observability/`, `docs/load/`, `.github/`, `project.env`; grounded on `7a59006` 2026-12-30.
> Decisions: [ADR 0001](../../../docs/adr/0001-monorepo-with-release-trains.md), [ADR 0002](../../../docs/adr/0002-release-steps-from-a-script.md).

## Stack

Docker Compose, bash, k6, Prometheus, Grafana, postgres-exporter, cAdvisor, GitHub Actions, release-please.

## Behaviour

- Name, ports and the load limit come from `project.env`; `scripts/lib.sh` loads it for every script.
- Release: flow 2 in [`system/data-flows.md`](../../system/data-flows.md).
- `load/lib.js` is the harness and stays the same in every stage; `load/main.js` holds the traffic: 25 timeline reads to 1 post, a tenth of the reads for page two, and one freshness probe per second beside it.
- `scripts/seed.sh` fills the database from `load/seed.sql` and writes `load/readers.json`, which k6 needs. The rows are the same every time.
- `load.sh` warms the service up before each run, without the probe. Its entry names every restart and out-of-memory kill.
- The knee is the first of three moments: read p99 over `KNEE_MS`, freshness p99 over `FRESH_MS`, 100 failed requests. Latencies over time come from k6's native histograms over the last 15 s, because k6's own percentile series cover the whole run so far.

## Public interface

- **Scripts**: `stack-up.sh`, `stack-down.sh`, `smoke.sh`, `obs-check.sh`, `seed.sh`, `load.sh`, `load-check.sh`, `release.sh`.

## Data

Volumes `pgdata` (Postgres) and `promdata` (Prometheus), kept by `stack-down.sh`.

## Config / ports

[`system/architecture.md`](../../system/architecture.md).
