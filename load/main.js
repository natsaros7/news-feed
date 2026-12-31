// This system's traffic: 25 timeline reads to 1 post, a tenth of the reads for page two, and beside it a probe that
// measures how long a new post takes to show. Needs load/readers.json from scripts/seed.sh.
import { SharedArray } from 'k6/data';
import http from 'k6/http';
import { Trend } from 'k6/metrics';
import { sleep } from 'k6';
import { BASE, harness, iterationTags } from './lib.js';

// one iteration is a post or a read of page one, and one read in nine goes on to page two:
// of 23.5 iterations 1 posts and 22.5 read 25 pages, so they send 26 requests
const ITERATIONS_PER_POST = 23.5;
const PAGE_TWO = 1 / 9;
const TEXT = 'lorem ipsum '.repeat(12);
const JSON_BODY = { 'Content-Type': 'application/json' };
const FRESH_CAP_MS = 10000;

const followed = new SharedArray('followed', () => JSON.parse(open('./readers.json')).followed); // index 0 is user 1
const probe = new SharedArray('probe', () => [JSON.parse(open('./readers.json')).probe]);

// true: a time. k6 exports only those in seconds, as scripts/load.sh expects
const timelineDuration = new Trend('timeline_duration', true); // the knee needs all reads in one series
const timelineByFollowed = new Trend('timeline_by_followed', true);
const freshnessDuration = new Trend('freshness_duration', true);

export const options = harness({
  requestsPerIteration: 26 / ITERATIONS_PER_POST,
  probe: 'freshness',
  inSummary: ['http_reqs{name:post}', 'http_reqs{name:page1}', 'http_reqs{name:page2}',
    'timeline_by_followed{followed:up to 100}', 'timeline_by_followed{followed:up to 500}',
    'timeline_by_followed{followed:up to 2000}', 'timeline_by_followed{followed:more}'],
});

const anyUser = () => 1 + Math.floor(Math.random() * followed.length);

function group(accounts) {
  const limit = [100, 500, 2000].find((max) => accounts <= max);
  return limit ? `up to ${limit}` : 'more';
}

function post(author, params) {
  return http.post(`${BASE}/api/posts`, JSON.stringify({ authorId: author, text: TEXT }), { headers: JSON_BODY, ...params });
}

function readPage(reader, name, query, tags, keepBody) {
  const res = http.get(`${BASE}/api/users/${reader}/timeline${query}`,
    { tags: { ...tags, name }, responseType: keepBody ? 'text' : 'none' });
  timelineDuration.add(res.timings.duration, tags);
  timelineByFollowed.add(res.timings.duration, { followed: group(followed[reader - 1]) });
  return res;
}

export default function run() {
  const tags = iterationTags();
  if (Math.random() < 1 / ITERATIONS_PER_POST) {
    post(anyUser(), { tags: { ...tags, name: 'post' } });
    return;
  }
  const reader = anyUser();
  const goesOn = Math.random() < PAGE_TWO;
  const first = readPage(reader, 'page1', '', tags, goesOn);
  const cursor = goesOn && first.status === 200 && first.json('nextCursor');
  if (cursor) readPage(reader, 'page2', `?cursor=${cursor}`, tags, false);
}

// The clock starts at the 201. Reading from just above the new id keeps newer posts from pushing it out of sight.
export function freshness() {
  const { author, reader } = probe[0];
  const created = post(author, { tags: { name: 'probe-post' }, responseType: 'text', timeout: '10s' });
  if (created.status !== 201) return; // counted as a failed request
  const start = Date.now();
  const id = created.json('id');
  let waited = 0;
  while (waited < FRESH_CAP_MS) {
    const page = http.get(`${BASE}/api/users/${reader}/timeline?cursor=${id + 1}&limit=1`,
      { tags: { name: 'probe-read' }, responseType: 'text', timeout: '10s' });
    waited = Math.min(Date.now() - start, FRESH_CAP_MS);
    if (page.status === 200 && page.json('items.0.id') === id) break;
    sleep(0.1);
    waited = Math.min(Date.now() - start, FRESH_CAP_MS);
  }
  freshnessDuration.add(waited);
}
