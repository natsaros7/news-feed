# releases — Requirements (as-built)

What the delivery and measurement tooling does today, with evidence.

| ID | Capability | Evidence |
|---|---|---|
| [REQ-REL-01] | `stack-up.sh local` builds every service from the working tree and starts the template stack; with a train folder it starts that train's pinned images | `scripts/stack-up.sh:6-14` |
| [REQ-REL-02] | `stack-down.sh` stops the stack and keeps volumes | `scripts/stack-down.sh:2-5` |
| [REQ-REL-03] | Postgres, service and edge containers have fixed CPU and memory limits, and ports bind to 127.0.0.1 | `releases/compose.template.yml:13-14`, `releases/compose.template.yml:29-30`, `releases/compose.template.yml:45-50` |
| [REQ-REL-04] | `smoke.sh` checks routing and the closed paths through the edge | `scripts/smoke.sh:8-17` |
| [REQ-REL-05] | `obs-check.sh` fails when a scrape target is down, Grafana is unhealthy or the dashboard set differs | `scripts/obs-check.sh:8-22` |
| [REQ-REL-06] | CI runs the build, the stack smoke test and the observability check on every pull request, and starts any train a pull request adds | `.github/workflows/ci.yml:29`, `.github/workflows/ci.yml:51-52`, `.github/workflows/ci.yml:109-114` |
| [REQ-REL-07] | A root `pom.xml` change fails the build until each service's marker is updated, so it is not left out of a release | `services/post-service/src/test/java/org/poc/newsfeed/post/ParentPomMarkerTest.java`, `services/post-service/parent-pom.sha256` |
| [REQ-REL-08] | Release steps run from an admin's machine; an image version is never overwritten; a train pins images by digest | `scripts/release.sh:2-6`, `.github/workflows/release.yml`, `scripts/cut-train.sh` |
| [REQ-REL-09] | `load.sh` runs one k6 test against the running stack and appends one journal entry with a verdict and its settings; the knee is read p99 over 300 ms, freshness p99 over 5 s or 100 failed requests, and the entry names which | `scripts/load.sh`, `project.env:7-16`, `docs/load/README.md` |
| [REQ-REL-10] | `load.sh` refuses to start while other containers run on the VM | `scripts/load.sh:45-47` |
| [REQ-REL-11] | `seed.sh` builds the same data set every time and refuses a filled database without `--reset` and a stack that was not started from this repo | `scripts/seed.sh`, `load/seed.sql`, `scripts/load-check.sh` |
| [REQ-REL-12] | CI checks the seed, the traffic's shares, the probe and two of the three knee causes with real containers | `.github/workflows/ci.yml`, `scripts/load-check.sh` |
