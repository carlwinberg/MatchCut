-- MCG-77 — single-use device-assertion nonces (replay protection).
--
-- The device-key bearer assertion (MCG-63) carries a unique `jti`. The verifier
-- records each accepted jti here and rejects any repeat within the assertion's
-- freshness window, so a captured assertion can't be replayed (an attacker who
-- observes one valid token can no longer present it a second time).
--
-- Rows are transient: once an assertion is past its freshness window the iat check
-- alone rejects it, so the nonce can be forgotten. DbNonceStore purges expired rows
-- on a throttle, so the table only ever holds a few minutes of traffic.

CREATE TABLE used_nonce (
    jti        text        NOT NULL PRIMARY KEY,
    expires_at timestamptz NOT NULL
);

-- Serves the periodic purge of expired rows (DELETE … WHERE expires_at < now()).
CREATE INDEX used_nonce_expiry_idx ON used_nonce (expires_at);
