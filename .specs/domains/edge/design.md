# edge — Design (as-built)

> Path `edge/`, no version of its own: each train carries a copy (`scripts/cut-train.sh`), grounded on `7a59006` 2026-12-30.
> Decision: the edge exists from v1, so public paths never change between stages (`docs/superpowers/specs/2026-12-30-news-feed-design.md:178`).

## Stack

nginx 1.31 alpine-slim, one server block in `edge/nginx.conf`, mounted read-only (`releases/compose.template.yml:43-54`).

## Behaviour

Flow 1 in [`system/data-flows.md`](../../system/data-flows.md). Closed paths answer 404 at the edge; everything else goes to post-service.

## Public interface

- **HTTP**: the public entry point of the system.

## Data

None.

## Config / ports

Listens on 80, published on the port in `project.env:4`. A train mounts its own copy through `EDGE_CONF`.
