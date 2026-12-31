#!/usr/bin/env bash
# Black-box checks through the edge. Each stage adds its own use cases above the closed-path checks.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
BASE=${1:-http://localhost:$EDGE_PORT}
status() { curl -s --max-time 10 -o /dev/null -w '%{http_code}' "$@" || true; }

# request METHOD PATH EXPECTED_STATUS [JSON]: fails on another status, prints the body
request() {
  local out args=(-s --max-time 10 -X "$1" -w '\n%{http_code}')
  [[ -z ${4:-} ]] || args+=(-H 'Content-Type: application/json' -d "$4")
  out=$(curl "${args[@]}" "$BASE$2" || true)
  [[ ${out##*$'\n'} == "$3" ]] || fail "$1 $2 expected $3, got: $out"
  echo "${out%$'\n'*}"
}
ids() { grep -oE '"id":[0-9]+' <<<"$1" | cut -d: -f2 | xargs || true; }
expect_ids() { [[ $(ids "$2") == "$3" ]] || fail "$1: expected posts [$3], got: $2"; }

# assign before use: a fail inside $(...) stops the script only when the assignment is the whole command
body=$(request POST /api/users 201 '{"name":"smoke reader"}'); reader=$(ids "$body")
body=$(request POST /api/users 201 '{"name":"smoke author"}'); author=$(ids "$body")
timeline=/api/users/$reader/timeline
request PUT "/api/users/$reader/following/$author" 204 >/dev/null
body=$(request POST /api/posts 201 "{\"authorId\":$author,\"text\":\"one\"}"); p1=$(ids "$body")
body=$(request POST /api/posts 201 "{\"authorId\":$author,\"text\":\"two\"}"); p2=$(ids "$body")
body=$(request POST /api/posts 201 "{\"authorId\":$author,\"text\":\"three\"}"); p3=$(ids "$body")

body=$(request GET "$timeline?limit=2" 200); expect_ids "first page" "$body" "$p3 $p2"
[[ $body == *"\"nextCursor\":$p2"* ]] || fail "first page must point to $p2, got: $body"
body=$(request GET "$timeline?limit=2&cursor=$p2" 200); expect_ids "second page" "$body" "$p1"
[[ $body != *nextCursor* ]] || fail "the last page must not have a nextCursor, got: $body"

request DELETE "/api/posts/$p3" 204 >/dev/null
body=$(request GET "$timeline" 200); expect_ids "after the delete" "$body" "$p2 $p1"
request DELETE "/api/users/$reader/following/$author" 204 >/dev/null
body=$(request GET "$timeline" 200); expect_ids "after the unfollow" "$body" ""

request GET "$timeline?limit=0" 400 >/dev/null
request GET /api/users/999999999/timeline 404 >/dev/null

# the service answers unknown paths with a ProblemDetail, the edge's own 404 is HTML: this proves the request got through
type=$(curl -s --max-time 10 -o /dev/null -w '%{http_code} %{content_type}' "$BASE/api/unknown" || true)
[[ $type == "404 application/problem+json"* ]] || fail "GET /api/unknown expected a 404 ProblemDetail from the service, got: $type"

# "/;x/..." passes the edge's regex; only Spring's path handling keeps it off the actuator, so a Boot bump must not change that
for path in /internal/x /actuator /actuator/health "/actuator;a=b/health" /actuator/prometheus "/;x/actuator/prometheus" "/;x/internal/x"; do
  code=$(status "$BASE$path")
  [[ $code == 404 ]] || fail "$path must not be routed (expected 404, got $code)"
done
echo "smoke OK"
