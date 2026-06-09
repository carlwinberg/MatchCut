-- MCG-60 — light integrity layer.
--
-- A flag recorded on the submission at score time. The soft-board rule: a flagged
-- run is WITHHELD from the public ranking (no leaderboard_entry), but it is still
-- stored and the player still gets their score + reveal. The answer key is never
-- withheld — this is server-side only and offline reveal is unaffected.

ALTER TABLE submission ADD COLUMN flagged boolean NOT NULL DEFAULT false;
ALTER TABLE submission ADD COLUMN flag_reason text;
