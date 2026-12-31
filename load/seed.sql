-- The load tests' data set. scripts/seed.sh runs it in one transaction. The fixed seed makes every run build the same rows.
-- Users 1 to 20,000 read and post. 20,001 is the largest account, 20,002 to 1,020,001 follow only that one and never read.
-- 1,020,002 is the freshness probe's author, 1,020,003 the probe's reader.
SET LOCAL session_replication_role = replica; -- no foreign key checks: 10 million of them would queue up in Postgres's 512 MiB
SELECT setseed(0.42);
TRUNCATE users, follows, posts RESTART IDENTITY;

INSERT INTO users (id, name) SELECT i, 'user-' || i FROM generate_series(1, 1020003) i;
SELECT setval(pg_get_serial_sequence('users', 'id'), 1020003);

-- Accounts followed per reader: log-normal, about 200 on average, cut at 5,000. Reader 1 follows exactly 5,000.
CREATE TEMP TABLE wanted ON COMMIT DROP AS
SELECT i AS reader,
       least(4999, greatest(1, round(exp(4.8 + sqrt(-2 * ln(1 - random())) * cos(2 * pi() * random())))))::int AS accounts
FROM generate_series(2, 20000) i;

INSERT INTO follows (follower_id, followee_id) SELECT 1, i FROM generate_series(2, 5001) i;
-- squaring the random number makes low ids popular: user 1 gets about 10,000 followers
INSERT INTO follows (follower_id, followee_id)
SELECT DISTINCT reader, picked
FROM (SELECT reader, 1 + floor(20000 * power(random(), 2))::bigint AS picked FROM wanted, generate_series(1, accounts)) p
WHERE picked <> reader;

INSERT INTO follows (follower_id, followee_id) SELECT i, 20001 FROM generate_series(20002, 1020001) i;
INSERT INTO follows (follower_id, followee_id) SELECT i, 20001 FROM generate_series(2, 20000) i WHERE random() < 0.5;
INSERT INTO follows (follower_id, followee_id) SELECT 1020003, i FROM generate_series(1, 199) i;
INSERT INTO follows (follower_id, followee_id) VALUES (1020003, 1020002);

INSERT INTO posts (author_id, body)
SELECT 1 + floor(random() * 20001)::bigint, repeat('lorem ipsum ', 12) FROM generate_series(1, 500000);
