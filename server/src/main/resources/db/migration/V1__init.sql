-- MCG-52 — initial score-backend schema.
--
-- The authoritative store for the soft weekly leaderboard. The re-scoring and
-- leaderboard-read logic is MCG-11; this migration only defines the tables, keys
-- and indexes that logic needs.
--
-- Postgres write-path TYPE note (cf. the project-wide write-path gotcha): the
-- writer (MCG-11, Kotlin/JDBC) must bind values whose types match these columns —
-- there is no DynamoDB-style schemaless slack. In particular `answers jsonb`
-- requires an explicit ::jsonb cast / PGobject; a plain String bind is rejected.
--
-- Flyway tracks applied versions in flyway_schema_history, so re-running migrate
-- is a no-op — these plain CREATEs intentionally do not use IF NOT EXISTS.

-- Pack / week reference. The service is authoritative on the open/close window
-- (the leaderboard accepts submissions only while a pack's window is open).
CREATE TABLE pack (
    pack_id      text        NOT NULL,
    pack_version integer     NOT NULL,
    title        text,
    opens_at     timestamptz NOT NULL,
    closes_at    timestamptz NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (pack_id, pack_version),
    CONSTRAINT pack_window_valid CHECK (closes_at > opens_at)
);

-- Raw submission audit record: the ordered answers + timing the client posted,
-- and the server's authoritative re-score. One row per handle per weekly pack —
-- a re-submission updates in place. A client-posted score is NEVER stored;
-- server_score is always computed server-side (the soft-board invariant).
CREATE TABLE submission (
    id           bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    handle       text        NOT NULL,
    pack_id      text        NOT NULL,
    pack_version integer     NOT NULL,
    answers      jsonb       NOT NULL,
    server_score integer     NOT NULL,
    submitted_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT submission_pack_fk FOREIGN KEY (pack_id, pack_version)
        REFERENCES pack (pack_id, pack_version),
    CONSTRAINT submission_one_per_week UNIQUE (handle, pack_id, pack_version)
);

-- Per-week leaderboard projection — denormalized for fast "top N + your rank"
-- reads. Upserted by the re-scorer (MCG-11). Ordering: score DESC, then fastest
-- total elapsed time as the tiebreak.
CREATE TABLE leaderboard_entry (
    pack_id          text        NOT NULL,
    pack_version     integer     NOT NULL,
    handle           text        NOT NULL,
    score            integer     NOT NULL,
    total_elapsed_ms bigint      NOT NULL,
    updated_at       timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (pack_id, pack_version, handle),
    CONSTRAINT leaderboard_pack_fk FOREIGN KEY (pack_id, pack_version)
        REFERENCES pack (pack_id, pack_version)
);

-- Ranking index. Serves both the top-N read
--   (… WHERE pack_id=$1 AND pack_version=$2 ORDER BY score DESC, total_elapsed_ms ASC LIMIT $n)
-- and the "your rank" count of strictly-better entries, scoped per weekly pack.
CREATE INDEX leaderboard_rank_idx
    ON leaderboard_entry (pack_id, pack_version, score DESC, total_elapsed_ms ASC);
