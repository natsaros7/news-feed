# 0004. The v1 timeline query takes the newest ids of each followed account

- Status: Proposed
- Date: 2026-12-30

## Context

In v1 every timeline read is answered from Postgres: the newest 20 posts of about 200 followed accounts, at most 5,000. v1 is the baseline
that later stages are compared with, so it has to be the best honest version of a query at read time, not a slow one built to lose.

The forms were tried on 2026-12-30 on a throwaway Postgres 19.0 with 1 CPU and 512 MiB: 20,000 readers, 4.9 million follows, 500,000 posts,
random readers, 8 connections, prepared statements, runs of 20 to 25 s. This measured the database alone. It is not a load result of the system.

| Form | Queries per second | Median |
|---|---|---|
| Newest 20 ids per followed account, merge, then read the bodies | 570 to 1,102 | 0.8 to 2.7 ms |
| Ids of all posts of the followed accounts, sort, then read the bodies | 498 to 615 | 2.5 to 3.0 ms |
| Plain join with `ORDER BY id DESC LIMIT 20` | 75 | 95 ms |
| Walk all posts from the newest, keep those of followed accounts | 73 | 97 ms |

With 2 million posts, four times as many, the first form ran at 401 to 445 per second and the second at 224 to 234.

## Options

| Option | Why it lost or won |
|---|---|
| Plain join and limit | The obvious query. It was about ten times slower. Rejected. |
| Walk the posts from the newest | Fast when followed accounts post often: 6 ms for a test reader who follows 5,000 (the chosen form: 23 ms). When they rarely post it reads most of the table: 3.7 s for a reader whose only followed account has no posts (the chosen form: under 1 ms). Rejected. |
| Sort all ids of the followed accounts | Close to the winner with 25 posts per author. Its cost grows with every post ever written. Rejected. |
| Newest ids per followed account, then merge | Its work is bounded by the accounts followed times the page size, however many posts exist. Chosen. |

## Decision

```sql
SELECT p.id, p.author_id, p.body, p.created_at
FROM (SELECT t.id
      FROM follows f
      CROSS JOIN LATERAL (SELECT id FROM posts
                          WHERE author_id = f.followee_id AND id < :cursor
                          ORDER BY id DESC LIMIT :limit) t
      WHERE f.follower_id = :reader
      ORDER BY t.id DESC LIMIT :limit) newest
JOIN posts p ON p.id = newest.id
ORDER BY p.id DESC
```

It uses the primary key of `follows` `(follower_id, followee_id)` and an index on `posts (author_id, id DESC)`. Once the table is vacuumed the ids
come from the index alone, and only the posts on the page are read from the table.

## Consequences

- A page costs one index lookup per followed account. Someone who follows 5,000 pays 25 times as much as someone who follows 200. The v1 load test measures that.
- Page ten costs about the same as page one.
- The query stays after v1: it fills a missing timeline and serves old pages in v3.
- Whether the plan stays this one is checked by a test on the shape of the plan, not on time.
