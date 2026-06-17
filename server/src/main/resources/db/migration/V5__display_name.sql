-- Player-chosen leaderboard name (MCG-91). A mutable label on the existing device
-- identity; the handle remains the stable identity. Nullable: null = not set yet,
-- in which case the leaderboard falls back to the handle.
ALTER TABLE identity ADD COLUMN display_name text;

-- The leaderboard joins identity by handle to surface the name, so index it.
-- (The primary key is public_key; handle is effectively-unique but not the PK.)
CREATE INDEX identity_handle_idx ON identity (handle);
