-- MCG-64 — device-key pseudonym registry.
--
-- The "registers it with the backend" record: one row per device public key, with
-- the handle derived from it. Auth itself stays stateless (the DeviceKeyVerifier
-- verifies the signature, MCG-63) — this is a registry for the board + future
-- moderation, not an auth gate. No PII: just a public key + its derived handle.

CREATE TABLE identity (
    public_key text        NOT NULL PRIMARY KEY, -- base64url of the X.509 public key
    handle     text        NOT NULL,             -- handleFor(public_key)
    created_at timestamptz NOT NULL DEFAULT now()
);
