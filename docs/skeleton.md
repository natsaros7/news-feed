# Start another system from this skeleton

The state right before the first use case is a bare service with everything around it: build rules, compose stack, monitoring, load harness, CI and
release steps. This is how the other repos of the series get the same base. Copy from the commit that merged the skeleton, not from a later one.

## What to choose

| Variable | Here | Meaning |
|---|---|---|
| `NAME` | `news-feed` | repo name, compose project, image prefix |
| `PKG` | `newsfeed` | Java package segment: `org.poc.<PKG>.<SVCNAME>` |
| `SVCNAME` | `post` | first service without `-service`; also its Java package; the database is `<SVCNAME>_service` |
| `EDGE`, `GRAFANA`, `PROM` | 8081, 3001, 9091 | host ports, so that several stacks can share one VM |
| `ADR` | `0002` | number for the decision about release steps; take the next free one when the target already has decisions |

## Copy

Run on a clean branch of the target repo, with bash. A file that already exists there is never overwritten: the skeleton's version lands beside
it as `<file>.skeleton`. `docs/superpowers/` and `LICENSE` are not copied.

```bash
bash <<'COPY'
set -euo pipefail
SRC=../news-feed
REF=$(git -C "$SRC" log origin/main --merges --grep=build/skeleton --format=%H -1) # the merge of the skeleton
NAME=rate-limiter PKG=ratelimiter SVCNAME=limiter EDGE=8083 GRAFANA=3003 PROM=9093 ADR=0004

UPPER=$(tr a-z A-Z <<<"$SVCNAME") Svc=$(tr a-z A-Z <<<"${SVCNAME:0:1}")${SVCNAME:1} tmp=$(mktemp -d)
git -C "$SRC" archive "${REF:?skeleton not merged yet}" -- . ':!docs/superpowers' ':!docs/skeleton.md' ':!LICENSE' | tar -xf - -C "$tmp"
(cd "$tmp" && find . -type f | sed 's|^\./||') | while read -r f; do
  perl -pi -e "s/news-feed/$NAME/g; s/newsfeed\.post\b/$PKG.$SVCNAME/g; s/newsfeed/$PKG/g; s/post([-_])service/$SVCNAME\$1service/g;
    s/PostService/${Svc}Service/g; s/POST_SERVICE/${UPPER}_SERVICE/g; s/ADR 0002/ADR $ADR/g; s/0002-release/$ADR-release/g; s/^# 0002\./# $ADR./;
    s/\b8081\b/$EDGE/g; s/\b3001\b/$GRAFANA/g; s/\b9091\b/$PROM/g" "$tmp/$f"
  to=$(sed "s|newsfeed/post/|$PKG/$SVCNAME/|; s|post-service|$SVCNAME-service|; s|PostService|${Svc}Service|; s|0002-release|$ADR-release|" <<<"$f")
  if [[ -e $to ]]; then to=$to.skeleton; echo "exists, merge by hand: $to"; fi
  mkdir -p "$(dirname "$to")" && cp -p "$tmp/$f" "$to"
done
shasum -a 256 pom.xml | cut -d' ' -f1 > "services/$SVCNAME-service/parent-pom.sha256"
COPY
```

## Then by hand

- Merge every `*.skeleton` file into the file beside it and delete it, `.gitignore` first and before any `git add`. `CLAUDE.md` needs the gates and the
  release line.
- `README.md`, the first lines of `CLAUDE.md` and `<description>` in both poms still describe a news feed.
- After the first release of a service, make its GHCR package public.
- In the decision about the monorepo (0001), check that every line is true for this system.
- `KNEE_STAT` and `KNEE_MS` in `project.env`: the latency limit from this system's design.
- `edge/nginx.conf`: the routes, and the timeouts if answers are slow or streamed.
- A repo without a database: remove `postgres` and `postgres-exporter` from `releases/compose.template.yml`, the `postgres` dashboard and scrape
  job, the datasource in `application.yml` and Testcontainers from the tests.

## Check

The repo has to be in a folder that the Colima VM mounts, or compose cannot find its config files. Run the gates in `CLAUDE.md`, then `K6_SCALE=0.1 JOURNAL=/tmp/check.md scripts/load.sh stress` with the observability profile up.

## When the first use case arrives

- `ArchitectureTest` fails until every layer rule is switched on, because the rules are ignored while there is no code.
- `load/main.js` gets the real traffic. Until then it asks for an unknown path, and its numbers mean nothing.
- `scripts/smoke.sh` gets the first real request.
