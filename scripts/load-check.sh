#!/usr/bin/env bash
# Checks the load harness itself against the running stack with the observability profile: the seed, the traffic's shares, the
# probe and how load.sh finds the knee. Deletes the database's content. Its latencies mean nothing.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
OUT=$(mktemp -d); trap 'rm -rf "$OUT"' EXIT
sql() { docker compose -p "$PROJECT" exec -T postgres sh -c 'psql -X -At -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "$1"' sh "$1" </dev/null; }
run() { # <name> <settings...>: one load run of 36 s at 100 requests per second, its journal entry in $OUT/<name>/README.md
  local name=$1; shift; mkdir -p "$OUT/$name"
  env JOURNAL="$OUT/$name/README.md" K6_SCALE=0.2 TARGET_RPS=100 "$@" "$ROOT/scripts/load.sh" load
  cat "$OUT/$name/README.md"
}
expect() { grep -qF -- "$2" "$OUT/$1/README.md" || fail "$1: the entry does not say: $2"; }
summary() { jq -e "$2" "$ROOT/load/results/$(sed -n 's/^## //p' "$OUT/$1/README.md").json" >/dev/null || fail "$1: not true: $2"; }

first=$("$ROOT/scripts/seed.sh" --reset)
rows=$(sql 'SELECT count(*) FROM posts')
"$ROOT/scripts/seed.sh" 2>/dev/null && fail "seed.sh replaced the data without --reset"
[[ $(sql 'SELECT count(*) FROM posts') == "$rows" ]] || fail "a refused seed.sh changed the data"
second=$("$ROOT/scripts/seed.sh" --reset)
[[ $first == "$second" ]] || fail "two seeds differ: $first / $second"
echo "$second"

run calm KNEE_MS=60000
expect calm "no knee"
shares='.metrics as $m | ($m["http_reqs{name:post}"].count) as $post | ($m["http_reqs{name:page1}"].count) as $one | ($m["http_reqs{name:page2}"].count) as $two'
summary calm "$shares | (\$post + \$one + \$two) as \$all | (\$post / \$all * 100 - 100 / 26 | fabs) < 2 and (\$two / (\$one + \$two) * 100 - 10 | fabs) < 2"
summary calm '.metrics["http_reqs{scenario:load}"].count / 36 / 100 - 1 | fabs < 0.05'
summary calm '.metrics.http_req_failed.value == 0'
summary calm '.metrics.freshness_duration | .count > 30 and .med >= 1 and .["p(99)"] < 1000'

run slow-reads KNEE_MS=1
expect slow-reads "the knee (timeline_duration p99 over 1 ms"

# the probe has to wait for a post that is not visible yet: its reader follows the author only some seconds into the run
follow='follower_id = 1020003 AND followee_id = 1020002'
sql "DELETE FROM follows WHERE $follow" >/dev/null
probes="SELECT count(*) FROM posts WHERE author_id = 1020002"
before=$(sql "$probes")
( for _ in $(seq 1 300); do (( $(sql "$probes") > before )) && break; sleep 0.2; done; sleep 3
  sql 'INSERT INTO follows (follower_id, followee_id) VALUES (1020003, 1020002)' >/dev/null ) &
run late-follow KNEE_MS=60000 FRESH_MS=1
wait
expect late-follow "the knee (freshness p99 over 1 ms"
summary late-follow '.metrics.freshness_duration.max | . > 2500 and . < 9000'
# At the end of the run the slow start must be out of the last 15 s: percentiles of the whole run would still show it, and
# place a knee too late
testid=$(sed -n 's/^## //p' "$OUT/late-follow/README.md")
end=$(sed -n 's/^- \*\*Date (UTC):\*\* \([0-9-]*\) [0-9:]* to \([0-9:]*\);.*/\1 \2/p' "$OUT/late-follow/README.md")
late=$(curl -sG "http://localhost:$PROM_PORT/api/v1/query" --data-urlencode "time=$(jq -rn --arg t "$end" '$t | strptime("%Y-%m-%d %H:%M:%S") | mktime')" \
  --data-urlencode "query=histogram_quantile(0.99, sum(rate(k6_freshness_duration_seconds{testid=\"$testid\"}[15s])))" | jq -r '.data.result[0].value[1]')
awk -v s="$late" 'BEGIN {exit !(s > 0 && s < 1)}' || fail "freshness p99 of the last 15 s is still $late s"
echo "load-check OK"
