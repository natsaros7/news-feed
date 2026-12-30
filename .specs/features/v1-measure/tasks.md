# v1-measure Stage v1 measured: how far a query at read time goes — Tasks

## ▶ Resume here

- **Goal:** v1's knee, its cause and both targets, from valid runs on one VM.
- **Before task 1:** `v1-query-timeline` is done.
- **By hand:** every task but 2 is done in the maintainer's session on the Mac. The factory does not edit shell scripts, cannot run the observability profile, has no k6 and cannot sample the VM,
  and a release needs an admin's login.
- **Gates:** S1 spec lint, G1 build, G3 stack smoke, G4 observability.

Deploy impact: none

- [ ] 1 **Seed.** `load/seed.sql`, `scripts/seed.sh` with its guard. By hand. Gate: S1, G3, two equal seeds, the guard refuses · after: none — [REQ-MSR-01] [REQ-MSR-02]
- [ ] 2 **Traffic and probe.** `load/main.js`, `load/lib.js`: the mix, page two, both trends, the probe. Gate: S1, G3 · after: 1 — [REQ-MSR-03] [REQ-MSR-04] [REQ-MSR-07]
- [ ] 3 **Knee, settings and journal.** By hand. `project.env`, `load/lib.js`, `scripts/load.sh` with the `-e` flags and the step table, `docs/load/README.md`. Gate: S1, G3, and the harness checks in the design's Tests, with `K6_SCALE=0.1` for all five tests · after: 2 — [REQ-MSR-04] [REQ-MSR-05] [REQ-MSR-06] [REQ-MSR-07]
- [ ] 4 **Dashboard.** By hand. Overview panels per the requirement. Gate: S1, G4 · after: 2 — [REQ-MSR-08]
- [ ] 5 **Release and train.** By hand. post-service's first release and the first train, each merge with the maintainer's word (ADR 0002). Gate: S1; CI starts the train · after: 3, 4 — [REQ-MSR-09]
- [ ] 6 **Measure the train.** By hand. The five runs in the design's order, at most 3 attempts each, then stop and record the gap as an open question. Gate: S1; valid entries only · after: 5 — [REQ-MSR-09]
- [ ] 7 **Publish the results.** By hand. Rows in `releases/README.md`, "v1: what broke first", the README's v1 row, `STAGE=v1` on the train, the releases domain page. Gate: S1 · after: 6 — [REQ-MSR-09]
- [ ] 8 **Story PR.** `### Behaviour`, `### Where to look`, `### Gates`, `### Review` blocks and the `Deploy impact:` line above · after: 7 — [REQ-MSR-05] [REQ-MSR-09]
