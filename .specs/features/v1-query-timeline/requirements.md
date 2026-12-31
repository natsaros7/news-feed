# v1-query-timeline Stage v1: the timeline is queried when it is read — Requirements

Status: Proposed (approved 2026-12-31)

Tracker: none. Branch `orch/v1-query-timeline/integration`. Size M.

## Why

Verified on main 2026-12-30 (`7a59006`): post-service has one class, its `main`, and no migration
(`git ls-files services/post-service/src/main`). The smoke test can only check that an unknown path answers 404.

- Stage v1 answers the first half of the system's question: do the work when a follower reads (design §4 and §6,
  `docs/superpowers/specs/2026-12-30-news-feed-design.md:68-75`). Nothing is stored per reader, so there is nothing to keep in sync.
- It is the baseline for v2 to v5, so it gets the best query found, not the obvious one. In a trial the obvious one was about ten times
  slower (ADR 0004).
- The public API is fixed here for all stages (`docs/superpowers/specs/2026-12-30-news-feed-design.md:168-181`).
- Load runs and dashboards are the next story, `v1-measure`. This one ends with a stack that serves correct timelines.

## User story

As a reader, I want the newest posts of the accounts I follow, in pages, so that I can catch up without visiting each account.

## Requirements

| ID | Requirement | Acceptance |
|---|---|---|
| [REQ-FEED-01] | **A user can be created.** `POST /api/users` `{name}` answers 201 with `{id, name}`. The name is present, has 1 to 50 characters and is not blank, otherwise 400 | `UserNameTest`; `UserApiIT#should_createUser_when_nameValid`, `#should_answer400_when_nameMissing` |
| [REQ-FEED-02] | **Following and unfollowing can be repeated.** `PUT` and `DELETE /api/users/{id}/following/{followeeId}` answer 204, also when nothing changes. Following yourself is 400, an unknown user on either side is 404 | `FollowApiIT`, one test per answer |
| [REQ-FEED-03] | **Nobody follows more than 5,000 accounts.** The next one is 409 and stores nothing, also when requests arrive at the same moment. Repeating a follow at the limit is still 204 | `FollowApiIT#should_stopAtLimit_when_followsAreConcurrent`, which also counts the stored rows, `#should_accept_when_repeatedAtLimit` |
| [REQ-FEED-04] | **A post can be created.** `POST /api/posts` `{authorId, text}` answers 201 with `{id, authorId, text, createdAt}`, after the commit. The text has 1 to 500 characters and is not blank, and both fields are present, otherwise 400. An unknown author is 404 | `PostTextTest`; `PostApiIT`, one test per answer |
| [REQ-FEED-05] | **Text is checked before the database sees it.** A character counts once, also outside the basic plane, such as an emoji. The NUL character and half of a surrogate pair are 400, not 500. Accepted text comes back unchanged | jqwik: any accepted text is stored and read back equal, `PostRepositoryIT`; `PostTextTest` |
| [REQ-FEED-06] | **A deleted post leaves every timeline.** `DELETE /api/posts/{id}` answers 204, also when it is already gone, and the next read no longer has it | `TimelineApiIT#should_hidePost_when_deleted` |
| [REQ-FEED-07] | **The timeline has the posts of followed accounts, newest first.** `GET /api/users/{id}/timeline` answers 200 with `{items, nextCursor}`; an item has the fields of a post. A user's own posts are not in it. Follows, unfollows, posts and deletes show in the next read (ADR 0003, ADR 0004) | jqwik `TimelineQueryIT`: for random users, follows, posts and deletes, the result equals a plain in-memory model |
| [REQ-FEED-08] | **Paging loses nothing and repeats nothing.** `cursor` is the `nextCursor` of the page before. A full page has one, a page that is not full does not. Every post committed before the first page appears exactly once, also when posts are added between pages, unless it is deleted or its author unfollowed meanwhile. A post that commits late with a lower id is the known gap of ADR 0003 | the same property test, walking all pages with every `limit` from 1 to 50 while posts are added |
| [REQ-FEED-09] | **Bad paging input is 400.** `limit` is 1 to 50, 20 when absent. `cursor` is a positive number | `TimelineControllerTest` |
| [REQ-FEED-10] | **An empty timeline is not an unknown user.** A user with nothing to read gets 200 with no items; an unknown user gets 404 | `TimelineApiIT#should_answer404_when_userUnknown`, `#should_answerEmpty_when_nothingFollowed` |
| [REQ-FEED-11] | **The cost of a page does not grow with the number of posts.** The query reads at most `limit` index entries per followed account | `TimelineQueryIT#should_readBoundedRows_when_authorsHaveManyPosts`, on the row counts of `EXPLAIN (ANALYZE, FORMAT JSON)`, not on time |
| [REQ-FEED-12] | **Every error is a ProblemDetail with fixed text.** The message names the rule that was broken and never repeats what the client sent | `ApiErrorsTest`, one case per status |
| [REQ-FEED-13] | **The smoke test walks the use cases through the edge.** Create, follow, post, read two pages, delete, unfollow, and one answer each of 400 and 404 | `scripts/smoke.sh` |

## Out of scope

- Load runs, seed data, k6 traffic, dashboards: story `v1-measure`.
- `users.follower_count` and the index for paging an account's followers. The design's data model has both, v1 reads neither, and they come with the stage
  that does (v4 and v3).
- Login: ids in the path are trusted, and the README says so.
- A retried `POST /api/posts` can create the post twice, the documented gap of the design.
- Reading one user or one post, changing a name, removing a user: no stage needs them.

## Open decisions

- None. The calls made here beyond the design are in `design.md` under Trade-offs.
