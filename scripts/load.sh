#!/usr/bin/env bash
# For measurements macOS and Colima; without Colima (CI) it uses the local Docker. Usage: [K6_SCALE=0.1] [K6_CPUS=4] [TARGET_RPS=n] [NOTE=text] [COLIMA_PROFILE=factory] load.sh load|stress|breakpoint|spike|soak
# Runs k6 against the stack that is already up (does not start or stop it), takes Grafana screenshots
# and appends one entry to docs/load/README.md. Needs COMPOSE_PROFILES=observability up for evidence.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
TEST=${1:?usage: load.sh load|stress|breakpoint|spike|soak}
case $TEST in load|stress|breakpoint|spike|soak) ;; *) echo "unknown test $TEST" >&2; exit 2 ;; esac
K6_IMAGE=${K6_IMAGE:-grafana/k6:2.4.0}
K6_CPUS=${K6_CPUS:-4}
# --cpus 0 would mean no limit, so a k6 limit must be above zero.
[[ $K6_CPUS =~ ^([1-9][0-9]*(\.[0-9]+)?|0\.[0-9]*[1-9][0-9]*)$ ]] || { echo "K6_CPUS must be a number above 0, got: $K6_CPUS" >&2; exit 2; }
vm() { bash -c "$1"; }; VM="$(uname -sm), $(getconf _NPROCESSORS_ONLN) CPU"
if command -v colima >/dev/null; then
  vm() { colima ssh -p "$COLIMA_PROFILE" -- bash -c "$1"; }
  VM="Colima \`$COLIMA_PROFILE\` $(colima list | awk -v p="$COLIMA_PROFILE" '$1==p {print $4" CPU, "$5" RAM, "$3}')"
fi
utc() { jq -rn --argjson t "$1" --arg f "${2:-%H:%M:%S}" '$t | strftime($f)'; } # BSD and GNU date differ
PROM=${PROM:-http://localhost:$PROM_PORT}
GRAFANA=${GRAFANA:-http://localhost:$GRAFANA_PORT}
JOURNAL=${JOURNAL:-$ROOT/docs/load/README.md}
IMG=$(dirname "$JOURNAL")/img # beside the journal, so its links work
RESULTS=$ROOT/load/results
TESTID=$TEST-$(date -u +%Y%m%d-%H%M%S)
NOTE=${NOTE:-}
# optional settings of project.env; the defaults are those of load/lib.js
KNEE_METRIC=${KNEE_METRIC:-http_req_duration}
FRESH_MS=${FRESH_MS:-}
BREAKPOINT_MAX=${BREAKPOINT_MAX:-20000}
STRESS_STEPS=${STRESS_STEPS:-200 500 1000 2000 4000 8000}
if [[ $TEST == soak ]]; then TARGET_RPS=${TARGET_RPS:-300}; else TARGET_RPS=${TARGET_RPS:-500}; fi
case $TEST in
  load|soak) SETTING="$TARGET_RPS req/s" ;;
  stress) SETTING="steps of $STRESS_STEPS req/s" ;;
  breakpoint) SETTING="100 to $BREAKPOINT_MAX req/s" ;;
  spike) SETTING="200, 2000, 200 req/s" ;;
esac
mkdir -p "$RESULTS" "$IMG"

compose() { docker compose -p "$PROJECT" "$@"; }
compose ps -q edge | grep -q . || { echo "stack is not up: run scripts/stack-up.sh local first" >&2; exit 1; }
[[ -f $ROOT/load/readers.json ]] || fail "no load/readers.json: run scripts/seed.sh --reset first"
# another container on the VM would skew this run, and this run would skew it
OTHERS=$(docker ps --format '{{.Names}}' | grep -v "^$PROJECT-" | tr '\n' ' ' || true)
[[ -z $OTHERS ]] || fail "other containers are running on the VM: $OTHERS"
# the system under test: every container of the stack except the observability profile
SUT=$(compose ps --format '{{.Service}}' | grep -vE '^(prometheus|grafana|postgres-exporter|cadvisor)$' | sort)
JVMS=$(services | grep -xF "$SUT" || true)
OBS=0; curl -sf --max-time 3 "$PROM/-/ready" >/dev/null && OBS=1
[[ $OBS == 1 ]] || echo "WARN: Prometheus not reachable, run has no metrics or screenshots" >&2

# --- VM idle sampler (validity rule: idle must stay >= 15%) ---
IDLE=$(mktemp)
( while :; do
    i=$(vm 'top -bn2 -d1' 2>/dev/null | grep '^%Cpu' | tail -1 | sed -E 's/.* ([0-9.]+) id.*/\1/') || true
    [[ -n ${i:-} ]] && echo "$(date +%s) $i" >> "$IDLE"
    sleep 3
  done ) & SAMPLER=$!
trap 'kill $SAMPLER 2>/dev/null || true; rm -f "$IDLE"; docker rm -f "k6-$TESTID" >/dev/null 2>&1 || true' EXIT

K6_OUT=()
[[ $OBS == 1 ]] && K6_OUT=(-o experimental-prometheus-rw)
restarts() { for c in $SUT; do echo "$c $(docker inspect -f '{{.RestartCount}}' "$PROJECT-$c-1")"; done; }

# a JVM that has just started answers its first requests slowly, and would put a knee where there is none
echo "== warm-up"
docker run --rm --name "k6-$TESTID" --cpus "$K6_CPUS" --memory 2g --network "${PROJECT}_default" -v "$ROOT/load:/load:ro" \
  -e BASE_URL=http://edge:80 -e TEST=warmup -e K6_SCALE="${K6_SCALE:-1}" -e STRESS_STEPS="$STRESS_STEPS" \
  "$K6_IMAGE" run --quiet --summary-mode=disabled /load/main.js || fail "the warm-up failed"

BEFORE=$(restarts)
START=$(date +%s)
echo "== $TESTID (k6 $K6_IMAGE, $K6_CPUS cpu, 2 GiB)"
K6_RC=0
docker run --name "k6-$TESTID" --cpus "$K6_CPUS" --memory 2g -e GOMEMLIMIT=1500MiB --network "${PROJECT}_default" \
  -v "$ROOT/load:/load:ro" \
  -e BASE_URL=http://edge:80 -e TEST="$TEST" -e K6_SCALE="${K6_SCALE:-1}" -e TARGET_RPS="$TARGET_RPS" \
  -e KNEE_STAT="$KNEE_STAT" -e KNEE_MS="$KNEE_MS" -e KNEE_METRIC="$KNEE_METRIC" -e FRESH_MS="$FRESH_MS" \
  -e BREAKPOINT_MAX="$BREAKPOINT_MAX" -e STRESS_STEPS="$STRESS_STEPS" \
  -e K6_PROMETHEUS_RW_SERVER_URL=http://prometheus:9090/api/v1/write -e K6_FEATURES=native-histograms \
  "$K6_IMAGE" run --quiet ${K6_OUT[@]+"${K6_OUT[@]}"} --tag "testid=$TESTID" \
  --summary-export /tmp/summary.json /load/main.js || K6_RC=$?
# copied out, not written to a mount: Colima can mount the home folder read-only
docker cp -q "k6-$TESTID:/tmp/summary.json" "$RESULTS/$TESTID.json" || echo "WARN: k6 left no summary" >&2
docker rm -f "k6-$TESTID" >/dev/null 2>&1 || true
# 125 is docker run itself failing (bad flag, more CPUs than the VM): k6 never ran, so no journal entry.
(( K6_RC == 125 )) && { echo "docker run failed before k6 started (exit 125); nothing journaled" >&2; exit 1; }
END=$(date +%s)
AFTER=$(restarts)
# "post-service +1 (out of memory)" for every container that restarted during the run; empty when none did
# Out of memory comes from the events: a container's own OOMKilled flag is cleared when it starts again.
# Passed through the environment, because the Mac's awk refuses a -v value with two lines, as after two kills.
OOM=$(docker events --since "$START" --until "$END" --filter event=oom --format '{{.Actor.Attributes.name}}')
RESTARTED=$(join <(echo "$BEFORE") <(echo "$AFTER") | OOM="$OOM" awk -v p="$PROJECT-" '
  $3>$2 {printf "%s%s +%d%s", s, $1, $3-$2, (index("\n" ENVIRON["OOM"] "\n", "\n" p $1 "-1\n") ? " (out of memory)" : ""); s=", "}')
sleep 20 # last scrapes and remote-write batch land in Prometheus
kill $SAMPLER 2>/dev/null || true

# --- helpers ---
q() { # instant query at time $2 (default END); prints the first value or n/a
  curl -sG "$PROM/api/v1/query" --data-urlencode "query=$1" --data-urlencode "time=${2:-$END}" \
    | jq -r '.data.result[0].value[1] // "n/a"'; }
qr() { # range series as "ts value" lines
  curl -sG "$PROM/api/v1/query_range" --data-urlencode "query=$1" --data-urlencode "start=$START" \
    --data-urlencode "end=$((END+20))" --data-urlencode step=5 | jq -r '.data.result[0].values[]? | "\(.[0]|floor) \(.[1])"'; }
num() { awk -v x="${1:-n/a}" -v k="${2:-1}" 'BEGIN{ if (x ~ /^-?[0-9.eE+-]+$/) printf "%.2f", x*k; else print "n/a" }'; }
sj() { jq -r "$1" "$RESULTS/$TESTID.json" 2>/dev/null || echo n/a; }
RATE="sum(rate(k6_http_reqs_total{testid=\"$TESTID\",scenario=\"$TEST\"}[30s]))" # without the probe's requests
# a k6 time over the last 15 s, in seconds: recent <metric> <quantile>. k6's own p95 series would not do: each value covers the
# whole run so far, so in a ramp it rises late and the knee looks later than it is. Histogram buckets are about 9% wide.
recent() { echo "histogram_quantile($2, sum(rate(k6_$1_seconds{testid=\"$TESTID\"}[15s]))) >= 0"; } # >= 0 drops NaN
cpu() { echo "sum(rate(container_cpu_usage_seconds_total{name=\"$PROJECT-$1-1\"}[30s]))"; }
# last_over_time, not a bare selector: a container's series stays visible for 5 min after its restart or removal
mem() { echo "max(last_over_time(container_memory_working_set_bytes{name=\"$PROJECT-$1-1\"}[15s]))"; }

# --- knee: first moment (20 s after start) where the k6 latency passes KNEE_MS, the freshness passes FRESH_MS or 100 requests
# have failed (a container killed under load shows as 502s before the latency moves); without one, evidence is taken at the highest achieved rate
KNEE=none; CAUSE=; T=$END
LIMITS="$KNEE_METRIC $KNEE_STAT over $KNEE_MS ms, ${FRESH_MS:+freshness p99 over $FRESH_MS ms, }100 failed requests"
# the first moment a series in seconds is above this many milliseconds, with the cause
over() { awk -v ms="$1" -v s=$((START+20)) -v cause="$2" '$1>=s && $2*1000>ms {print $1, cause; exit}'; }
if [[ $OBS == 1 ]]; then
  read -r KNEE CAUSE <<<"$({ qr "$(recent "$KNEE_METRIC" "0.${KNEE_STAT#p}")" | over "$KNEE_MS" "$KNEE_METRIC $KNEE_STAT over $KNEE_MS ms"
    [[ -z $FRESH_MS ]] || qr "$(recent freshness_duration 0.99)" | over "$FRESH_MS" "freshness p99 over $FRESH_MS ms"
    # / 1000: over() multiplies by 1,000
    qr "sum(k6_http_reqs_total{testid=\"$TESTID\",expected_response=\"false\"}) / 1000" | over 99 "100 failed requests"
  } | sort -s -n -k1,1 | head -1)"
  KNEE=${KNEE:-none}
  if [[ $KNEE != none ]]; then T=$KNEE; [[ -n $RESTARTED ]] && T=$((KNEE-10)) # after a restart the knee instant shows the new, idle container
  else T=$(qr "$RATE" | sort -k2 -g | tail -1 | cut -d' ' -f1); T=${T:-$END}; fi
fi
# drops in the sample step of the knee itself are a symptom (k6 waits on a dying service), so validity looks one step earlier
[[ $KNEE == none ]] && VAL_END=$END || VAL_END=$((KNEE-5))

# --- validity ---
DROPPED_PRE=n/a; [[ $OBS == 1 ]] && DROPPED_PRE=$(q "max(k6_dropped_iterations_total{testid=\"$TESTID\"})" "$VAL_END")
MIN_IDLE=$(awk -v s="$START" -v e="$VAL_END" '$1>=s && $1<=e {if (m==""||$2<m) m=$2} END{print (m==""?"n/a":m)}' "$IDLE")
REASONS=(); UNVERIFIED=()
[[ $OBS == 1 ]] || UNVERIFIED+=("Prometheus was not reachable")
if [[ $DROPPED_PRE == n/a ]]; then
  # k6 only writes the series once something was dropped: absent is 0 when the run's other k6 series are there, else remote-write failed
  [[ $OBS == 1 && $(q "count(k6_http_reqs_total{testid=\"$TESTID\"})" "$VAL_END") == n/a ]] && UNVERIFIED+=("no k6 series for this testid in Prometheus (remote-write failed?)")
  DROPPED_PRE=0
fi
# without them there is no knee to find, which must not read as "stayed fast"
[[ $OBS == 1 && $(q "count(k6_${KNEE_METRIC}_seconds{testid=\"$TESTID\"})" "$VAL_END") == n/a ]] && UNVERIFIED+=("no $KNEE_METRIC histograms in Prometheus")
[[ ${K6_SCALE:-1} == 1 ]] || UNVERIFIED+=("K6_SCALE=$K6_SCALE is too short to reach the limits")
[[ $MIN_IDLE == n/a ]] && UNVERIFIED+=("no VM idle samples (top failed)")
awk -v d="$DROPPED_PRE" 'BEGIN{exit !(d>0)}' && REASONS+=("k6 dropped $(num "$DROPPED_PRE") iterations before the knee")
[[ $MIN_IDLE != n/a ]] && awk -v i="$MIN_IDLE" 'BEGIN{exit !(i<15)}' && REASONS+=("VM idle fell to ${MIN_IDLE}% (< 15%) before the knee")
jq -e .metrics.http_reqs "$RESULTS/$TESTID.json" >/dev/null 2>&1 || UNVERIFIED+=("no k6 summary")
DROP=$(sj '.metrics.dropped_iterations.count // 0')
[[ $KNEE == none && $DROP =~ ^[1-9] ]] && REASONS+=("k6 summary reports $DROP dropped iterations and no knee was found")
[[ $K6_RC == 137 ]] && REASONS+=("k6 was OOM-killed")
[[ $K6_RC != 0 && $K6_RC != 99 && $K6_RC != 137 ]] && REASONS+=("k6 exit code $K6_RC")
if (( ${#REASONS[@]} )); then VERDICT="INVALID: $(IFS=';'; echo "${REASONS[*]}")"
elif (( ${#UNVERIFIED[@]} )); then VERDICT="UNVERIFIED: $(IFS=';'; echo "${UNVERIFIED[*]}")"
else VERDICT="valid"; fi

# --- screenshots (a failure must not lose the journal entry) ---
SNAP="**Screenshots:** [overview](img/$TESTID-overview.png), [k6](img/$TESTID-k6.png)"
RANGE="from=$(( (START-30)*1000 ))&to=$(( (END+30)*1000 ))"
if [[ $OBS == 1 ]]; then
  "$ROOT/scripts/grafana-snap.sh" $(( (START-30)*1000 )) $(( (END+30)*1000 )) "$TESTID" "$IMG" \
    || { SNAP="**Note:** screenshots failed (the run data is in Prometheus)"; echo "WARN: screenshots failed" >&2; }
fi

# --- journal entry ---
first() { # <label> <expr> <threshold>: when the series first reaches the threshold, and the achieved rate then
  local t; t=$(qr "$2" | awk -v s=$((START+20)) -v th="$3" '$1>=s && $2>=th {print $1; exit}')
  if [[ -z $t ]]; then echo "    - $1: not reached"; else
    echo "    - $1: $(utc "$t") UTC at about $(num "$(q "$RATE" "$t")") req/s"; fi; }
# the subquery samples on its own 5 s grid and can miss the value at T, so the peak is the higher of the two
peak() { num "$( { q "max_over_time(($1)[$((T-START))s:5s])" "$T"; q "$1" "$T"; } | sort -g | tail -1)" "${2:-1}"; }
at() { num "$(q "$1" "$T")" "${2:-1}"; }
# %s in the query is the quantile
latency() { local m sep=""; for m in 50 95 99; do printf '%sp%s %s ms' "$sep" "$m" "$(num "$(q "${1//%s/0.$m}" "$2")" 1000)"; sep=", "; done; }
# a k6 metric's whole run from the summary, exact: summary <metric or tagged part>
summary() { jq -r --arg m "$1" '.metrics[$m] // {} | def ms: if . == null then "n/a" else "\(. * 100 | round / 100) ms" end;
  "p50 \(.med | ms), p95 \(.["p(95)"] | ms), p99 \(.["p(99)"] | ms) (\(.count // 0) values)"' "$RESULTS/$TESTID.json" 2>/dev/null || echo n/a; }
tag() { local t=${1#*\{}; t=${t%\}}; echo "${t/:/ }"; } # http_reqs{name:post} -> name post
# the tagged parts of load/main.js's inSummary that have this statistic: p(99) for times, rate for counts
parts() { jq -r --arg s "$1" '.metrics | to_entries[] | select((.key | test("^(?!http_req_).*\\{")) and .value[$s] != null) | .key' "$RESULTS/$TESTID.json" 2>/dev/null || true; }
container_table() {
  echo "  | Container | Limits | CPU at the moment / peak | Memory at the moment / peak (MiB) |"
  echo "  |---|---|---|---|"
  local c lim
  for c in $SUT; do
    lim=$(docker inspect "$PROJECT-$c-1" --format '{{.HostConfig.NanoCpus}} {{.HostConfig.Memory}}' | awk '{printf "%s CPU, %d MiB", $1/1e9, $2/1048576}')
    echo "  | $c | $lim | $(at "$(cpu "$c")") / $(peak "$(cpu "$c")") | $(at "$(mem "$c")" 9.5367431640625e-7) / $(peak "$(mem "$c")" 9.5367431640625e-7) |"
  done; }
first_reached() {
  local c n m
  for c in $SUT; do
    read -r n m <<<"$(docker inspect "$PROJECT-$c-1" --format '{{.HostConfig.NanoCpus}} {{.HostConfig.Memory}}')"
    (( n > 0 )) && first "$c CPU at 90% of its limit" "$(cpu "$c")" "$(awk -v n="$n" 'BEGIN{print n*0.9/1e9}')"
    (( m > 0 )) && first "$c memory at 94% of its limit" "$(mem "$c")" "$(awk -v m="$m" 'BEGIN{printf "%d", m*0.94}')"
  done
  for c in $JVMS; do
    first "$c Hikari pending at 5" "hikaricp_connections_pending{application=\"$c\"}" 5
    first "$c Tomcat busy threads at 180 of 200" "tomcat_threads_busy_threads{application=\"$c\"}" 180
  done
  first "k6 dropped iterations above 0" "max(k6_dropped_iterations_total{testid=\"$TESTID\"})" 1; }
ERR=$(sj '.metrics.http_req_failed.value // .metrics.http_req_failed.rate')
TRAIN=$(docker inspect "$PROJECT-edge-1" --format '{{index .Config.Labels "com.docker.compose.project.config_files"}}')
case $TRAIN in *compose.template.yml) DIRTY=$(git -C "$ROOT" status --porcelain -- . ':!docs/load'); TRAIN="local @ $(git -C "$ROOT" rev-parse --short HEAD)${DIRTY:+-dirty}" ;; *) TRAIN=$(basename "$(dirname "$TRAIN")") ;; esac
{
cat <<ENTRY

## $TESTID

- **Date (UTC):** $(utc "$START" '%Y-%m-%d %H:%M:%S') to $(utc "$END"); train: $TRAIN; test: \`$TEST\`${K6_SCALE:+ (K6_SCALE=$K6_SCALE)}
- **Verdict:** $VERDICT
- **Settings:** $SETTING; knee at the first of: $LIMITS
- **VM and images:** $VM; k6 $K6_CPUS CPU, 2 GiB; $(compose ps --format '{{.Service}}={{.Image}}' | grep -E "^($(echo $SUT | tr ' ' '|'))=" | tr '\n' ' ')
- **k6 summary:** achieved $(num "$(sj ".metrics[\"http_reqs{scenario:$TEST}\"].rate // .metrics.http_reqs.rate")") req/s (whole run), p50 $(num "$(sj '.metrics.http_req_duration.med')") ms, p95 $(num "$(sj '.metrics.http_req_duration["p(95)"]')") ms, p99 $(num "$(sj '.metrics.http_req_duration["p(99)"]')") ms, errors $(num "$ERR" 100)%, dropped iterations $DROP, k6 exit code $K6_RC
- **Before the knee:** lowest VM idle ${MIN_IDLE}%, dropped iterations $(num "$DROPPED_PRE")
- **Container restarts during the run:** ${RESTARTED:-none}; out-of-memory kills, also of a single process: $([[ -z $OOM ]] && echo none || sort <<<"$OOM" | uniq -c | awk '{printf "%s%s %d", s, $2, $1; s=", "}')
ENTRY
[[ $KNEE_METRIC == http_req_duration ]] || echo "- **\`$KNEE_METRIC\`, whole run:** $(summary "$KNEE_METRIC")"
while read -r part; do [[ -z $part ]] || echo "  - $(tag "$part"): $(summary "$part")"; done <<<"$(parts "p(99)")"
[[ -z $FRESH_MS ]] || echo "- **Freshness, whole run:** $(summary freshness_duration), one probe per second, not in the rate"
echo "- **Requests:** $(while read -r part; do [[ -z $part ]] || echo "$(sj ".metrics[\"$part\"].count") $(tag "$part")"; done <<<"$(parts rate)" | paste -sd, -)"
[[ -n $NOTE ]] && echo "- **Note:** $NOTE"
if [[ $OBS == 1 ]]; then
cat <<ENTRY
- **Evidence at $([[ $KNEE == none ]] && echo "the peak rate (no knee)" || echo "the knee ($CAUSE$([[ -n $RESTARTED ]] && echo '; taken 10 s earlier, because a container restarted'))"), $(utc "$T") UTC, 30 s rates:**
  - achieved $(at "$RATE") req/s, target $(at "max(k6_target_rps{testid=\"$TESTID\"})"); $KNEE_METRIC of the last 15 s $(latency "$(recent "$KNEE_METRIC" %s)" "$T")

$(container_table)

$(for c in $JVMS; do echo "  - $c: Hikari active $(at "hikaricp_connections_active{application=\"$c\"}") and pending $(at "hikaricp_connections_pending{application=\"$c\"}"), Tomcat busy $(at "tomcat_threads_busy_threads{application=\"$c\"}"); peaks $(peak "hikaricp_connections_active{application=\"$c\"}"), $(peak "hikaricp_connections_pending{application=\"$c\"}"), $(peak "tomcat_threads_busy_threads{application=\"$c\"}")"; done)
  - Postgres transactions per second: $(at 'sum(rate(pg_stat_database_xact_commit[30s]))')
  - edge log lines \`Address not available\` (source ports exhausted): $(docker logs "$PROJECT-edge-1" --since "$START" 2>&1 | grep -c 'Address not available' || true)
  - **first reached** (5 s resolution):
$(first_reached)
$(if [[ $TEST == stress ]]; then echo "  - **per step** ($KNEE_METRIC, the whole step):"; for st in $STRESS_STEPS; do echo "    - $st req/s: $(latency "histogram_quantile(%s, sum(last_over_time(k6_${KNEE_METRIC}_seconds{testid=\"$TESTID\",step=\"$st\",expected_response!=\"false\"}[$((END-START+30))s])))" "$((END+20))")"; done; fi)
- $SNAP
- **Grafana:** \`$GRAFANA/d/overview?orgId=1&$RANGE\` (k6 dashboard: \`/d/k6\` with \`var-testid=$TESTID\`)
ENTRY
fi
} >> "$JOURNAL"
echo "journal entry appended: $TESTID ($VERDICT)"
echo "Grafana: $GRAFANA/d/overview?orgId=1&$RANGE"
