// The load harness, the same in every stage: one open-arrival scenario per TEST and the knee threshold.
// load/main.js holds this system's traffic. Run through scripts/load.sh.
import exec from 'k6/execution';
import { Gauge } from 'k6/metrics';

export const BASE = __ENV.BASE_URL || 'http://edge:80';
const SCALE = Number(__ENV.K6_SCALE || 1);
const TEST = __ENV.TEST || 'load';
const KNEE = `p(${(__ENV.KNEE_STAT || 'p99').slice(1)})<${__ENV.KNEE_MS || 300}`;
const KNEE_METRIC = __ENV.KNEE_METRIC || 'http_req_duration'; // a trend of load/main.js when some requests must not count
const targetRps = new Gauge('target_rps'); // the overview dashboard draws this as the target line

// open arrival model. maxVUs is bounded (~370 KB per VU, k6 gets 2 GiB) so k6 is not OOM-killed: when it is
// reached k6 reports dropped_iterations, which marks the run invalid.
const pool = { preAllocatedVUs: 1000, maxVUs: 2000 };
const numbers = (list) => list.trim().split(/\s+/).map(Number);

// [[rate, seconds], ...] as flat steps (1 s ramp between them); rateAt(elapsed) feeds the target_rps gauge and the step tag
function steps(list) {
  const stages = []; const edges = []; let t = 0;
  list.forEach(([rate, sec]) => {
    const d = Math.max(2, Math.round(sec * SCALE));
    stages.push({ target: rate, duration: '1s' }, { target: rate, duration: `${d - 1}s` });
    t += d; edges.push([t, rate]);
  });
  return {
    seconds: t,
    scenario: { executor: 'ramping-arrival-rate', startRate: list[0][0], stages, ...pool },
    rateAt: (e) => (edges.find(([end]) => e < end) || edges[edges.length - 1])[1],
  };
}

let p;
const thresholds = {};
if (TEST === 'load') p = steps([[Number(__ENV.TARGET_RPS || 500), 180]]);
else if (TEST === 'stress') p = steps(numbers(__ENV.STRESS_STEPS || '200 500 1000 2000 4000 8000').map((r) => [r, 60]));
else if (TEST === 'spike') p = steps([[200, 60], [2000, 30], [200, 120]]);
else if (TEST === 'soak') p = steps([[Number(__ENV.TARGET_RPS || 300), 1800]]);
else if (TEST === 'warmup') p = steps([[numbers(__ENV.STRESS_STEPS || '200')[0], 30]]); // scripts/load.sh runs it before every test
else if (TEST === 'breakpoint') {
  const d = Math.max(2, Math.round(600 * SCALE));
  const max = Number(__ENV.BREAKPOINT_MAX || 20000);
  p = {
    seconds: d,
    scenario: { executor: 'ramping-arrival-rate', startRate: 100, stages: [{ target: max, duration: `${d}s` }], ...pool },
    rateAt: (e) => 100 + ((max - 100) * e) / d,
  };
  // cumulative over the run, so the abort comes later than the true knee: the Prometheus time series locate the knee
  thresholds[KNEE_METRIC] = [{ threshold: KNEE, abortOnFail: true, delayAbortEval: '10s' }];
  if (__ENV.FRESH_MS) thresholds.freshness_duration = [{ threshold: `p(99)<${__ENV.FRESH_MS}`, abortOnFail: true, delayAbortEval: '10s' }];
  thresholds.http_req_failed = [{ threshold: 'rate<0.01', abortOnFail: true, delayAbortEval: '10s' }];
} else throw new Error(`unknown TEST ${TEST}`);

const shared = {
  // no `url` system tag: every id in a path would be its own series, which costs k6 CPU and memory. Tag requests with `name`.
  systemTags: ['status', 'method', 'name', 'expected_response', 'scenario', 'error_code'],
  discardResponseBodies: true,
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max', 'count'],
};

/**
 * k6's options for this TEST. All settings are optional.
 * requestsPerIteration: keeps the rates of a test in requests per second when an iteration sends more or less than one.
 * probe: name of an exported function that runs once per second beside the traffic, in a scenario of its own.
 * inSummary: tagged parts of metrics, such as 'http_reqs{name:x}'. k6 leaves them out of its summary unless a threshold names them.
 */
export function harness({ requestsPerIteration = 1, probe, inSummary = [] } = {}) {
  const scenarios = { [TEST]: { ...p.scenario, timeUnit: `${requestsPerIteration * 1000}ms` } };
  if (probe && TEST !== 'warmup') {
    scenarios.probe = {
      executor: 'constant-arrival-rate', exec: probe, rate: 1, timeUnit: '1s', duration: `${p.seconds}s`, preAllocatedVUs: 40, maxVUs: 40,
    };
  }
  const always = [`http_reqs{scenario:${TEST}}`, ...inSummary]
    .map((part) => [part, [part.startsWith('http_reqs') ? 'count>=0' : 'max>=0']]);
  return { ...shared, scenarios, thresholds: { ...thresholds, ...Object.fromEntries(always) } };
}

export const options = harness(); // for traffic that needs no settings

// call once per iteration: records the target rate and returns the tags for its requests
export function iterationTags() {
  const rate = p.rateAt((Date.now() - exec.scenario.startTime) / 1000);
  targetRps.add(rate);
  return TEST === 'stress' ? { step: String(rate) } : {}; // per-step series; a tag on the ramp would be one series per rate
}
