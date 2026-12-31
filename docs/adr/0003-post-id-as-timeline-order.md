# 0003. The post id is the timeline's order and its page cursor

- Status: Accepted
- Date: 2026-12-30

## Context

A home timeline shows the newest posts first, in pages, while new posts keep arriving. The order has to be the same in every stage: a
Postgres query in v1, a Redis sorted set from v3, and a merge of both in v4.

## Options

| Option | Why it lost or won |
|---|---|
| Page number and offset | Every new post shifts the pages, so readers see posts twice. Deep pages read and discard all rows before them. Rejected. |
| `created_at`, with the id to break ties | The time a reader expects. The cursor has two parts, every index carries both, and a Redis score holds only one number. Rejected. |
| An id that contains the time (UUIDv7, Snowflake) | Needs no central sequence, which matters once posts are spread over several databases. A UUID does not fit a Redis score, and Snowflake needs a worker id per instance. Rejected here; the paper stage needs it. |
| A number from a Postgres sequence | One number is the order, the cursor and the Redis score, and it has no ties. Chosen. |

## Decision

Post ids come from one Postgres sequence. Newest first means highest id first. The cursor is the id of the last post on the page, and the
next page holds ids below it.

## Consequences

- A page never repeats a post, and new posts at the top do not move the pages below.
- An id is taken before its transaction commits. Of two posts written at the same moment, the lower id can become visible second. A reader who
  is already past that point sees it only after a refresh.
- Ids can be guessed and show how many posts exist. There is no private data here, so this is accepted.
- `created_at` is shown to the reader and never sorted by.
- All posts must get their ids from one place. That ends at the point where one Postgres can no longer take all the writes.
