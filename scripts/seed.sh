#!/usr/bin/env bash
# Usage: [COLIMA_PROFILE=factory] seed.sh [--reset]
# Fills the running stack of this repo with the load tests' data set (load/seed.sql), prints its figures and writes
# load/readers.json for k6. Empties the tables first, so it needs --reset when they hold data.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
[[ $# == 0 || ( $# == 1 && $1 == --reset ) ]] || { echo "usage: seed.sh [--reset]" >&2; exit 2; }
SOCKET=$HOME/.colima/${COLIMA_PROFILE:-factory}/docker.sock # the VM that load.sh measures
if [[ -z ${DOCKER_HOST:-} && -S $SOCKET ]]; then export DOCKER_HOST=unix://$SOCKET; fi

sql() { docker compose -p "$PROJECT" exec -T postgres \
  sh -c 'exec psql -X -q -At -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" "$@"' psql "$@"; }

filled=$(sql -c 'SELECT EXISTS (SELECT FROM users)' </dev/null) || fail "cannot read the database: is the stack up?"
[[ $filled == f || ${1:-} == --reset ]] || fail "the database holds data; --reset deletes all of it and seeds again"

sql --single-transaction -f - < "$ROOT/load/seed.sql" >/dev/null
sql -c 'VACUUM ANALYZE' </dev/null

out=$ROOT/load/readers.json
sql -f - > "$out.tmp" <<'SQL'
SELECT json_build_object('followed', json_agg(accounts ORDER BY id), 'probe', json_build_object('author', 1020002, 'reader', 1020003))
FROM (SELECT u.id, count(f.followee_id) AS accounts
      FROM users u LEFT JOIN follows f ON f.follower_id = u.id
      WHERE u.id <= 20000 GROUP BY u.id) r;
SQL
mv "$out.tmp" "$out"

figures=$(sql -f - <<'SQL'
SELECT 'users ' || count(*) FROM users;
SELECT 'follows ' || count(*) FROM follows;
SELECT 'posts ' || count(*) FROM posts;
SELECT 'accounts followed per reader: average ' || round(avg(n)) || ', median ' || percentile_disc(0.5) WITHIN GROUP (ORDER BY n)
       || ', max ' || max(n)
FROM (SELECT count(*) AS n FROM follows WHERE follower_id <= 20000 GROUP BY follower_id) r;
SELECT 'followers of the largest account ' || max(n) || E'\naccounts with more than 1000 followers ' || count(*) FILTER (WHERE n > 1000)
       || ', 5000 ' || count(*) FILTER (WHERE n > 5000) || ', 10000 ' || count(*) FILTER (WHERE n > 10000)
FROM (SELECT count(*) AS n FROM follows GROUP BY followee_id) a;
SQL
)
echo "$figures"
[[ $figures == *", max 5000"* ]] || fail "one reader has to follow exactly 5000 accounts, and nobody more"
