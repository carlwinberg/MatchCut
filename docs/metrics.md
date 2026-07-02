# Engagement metrics

Privacy-clean product metrics derived from the score backend's own tables (epic
MCG-182, first slice MCG-183). No third-party analytics SDK; every figure is an
aggregate over `submission` / `identity` / `pack`, so no per-user data leaves the DB.

This is the "middle of the funnel" the Play Console can't see — who actually plays each
week and whether they come back. Play remains the source for store, subscription, and
crash metrics; this is the in-app engagement layer.

## Endpoint

`GET /admin/metrics` → JSON (`MetricsReport`). Guarded by a **separate** admin bearer
token, distinct from the device-key (`score`) auth:

```
curl -H "Authorization: Bearer $ADMIN_TOKEN" https://api.matchcutgame.app/admin/metrics
```

Set `ADMIN_TOKEN` as a secret env var on the container. **If it is unset the route is
not installed at all** — metrics are never exposed by default. (Deploy note: like every
container env change, set it via the deploy pipeline; see `docs/deployment.md`.)

Response shape: `totals` (lifetime), `funnel` (conversion), `weeks[]` (per weekly pack),
`retention[]` (each consecutive pack pair), `cohorts` (new-vs-returning, latest week).

### Conversion funnel + cohorts (MCG-185)

`funnel` is the revenue model's funnel from existing data — `registered` → `everPlayed`
(submitted ≥1 run) → `named` (set a leaderboard name, the engagement leading indicator).
The three free stages are the lifetime `totals` presented as an ordered conversion. The
free→paid stage (`funnel.paid`) is **null until a paid tier (Club/IAP) exists** and Play's
purchase signal (Real-time Developer Notifications / the Play Developer API) is wired to
the player identity — that attribution work is its own follow-up ticket, blocked.

`cohorts` splits the **latest week's** active players by `identity.created_at`: `newActive`
registered on/after that pack opened, `returningActive` earlier (an active handle with no
identity row counts as returning).

### HTML dashboard (MCG-184)

`GET /admin/dashboard` renders the same `MetricsReport` as a small server-rendered HTML
page (stat tiles, a weekly-active sparkline, and the weeks + retention tables) so the
numbers can be read in a browser instead of as raw JSON. It's in-house — no third-party
dashboard, no external assets — so it stays EU-resident.

It's gated by the same `ADMIN_TOKEN`, but over **HTTP Basic** rather than bearer, so a
browser prompts for credentials natively (a bearer header can't be set on a plain
navigation). Any username; the **password is the token**. Only installed when
`ADMIN_TOKEN` is set, same as the JSON route. Always serve it over HTTPS.

```
open https://api.matchcutgame.app/admin/dashboard   # browser prompts; password = $ADMIN_TOKEN
```

## Canonical SQL (run by hand)

The repository runs exactly these. Handy for ad-hoc checks via `psql`.

**Totals**

```sql
SELECT (SELECT count(*) FROM identity)                                AS registered_players,
       (SELECT count(DISTINCT handle) FROM submission)                AS ever_played,
       (SELECT count(*) FROM identity WHERE display_name IS NOT NULL) AS named_players;
```

The funnel reuses these three counts (registered → ever_played → named); `paid` is not
queried — it stays null until the paid tier + Play purchase-signal wiring exists.

**New-vs-returning cohorts (latest week)**

Splits the latest pack's active players by whether they registered before or after that
pack opened.

```sql
WITH latest AS (
    SELECT pack_id, opens_at FROM pack ORDER BY opens_at DESC, pack_id DESC LIMIT 1
),
active AS (
    SELECT DISTINCT s.handle FROM submission s JOIN latest l ON s.pack_id = l.pack_id
)
SELECT (SELECT pack_id FROM latest)                                              AS latest_pack_id,
       count(*) FILTER (WHERE i.created_at >= l.opens_at)                        AS new_active,
       count(*) FILTER (WHERE i.created_at <  l.opens_at OR i.created_at IS NULL) AS returning_active
FROM active a
CROSS JOIN latest l
LEFT JOIN identity i ON i.handle = a.handle;
```

**Weekly active players (WAP) + average score**

`submission` is one row per (handle, pack) (`submission_one_per_week`), so the active
count is just `count(handle)` per pack.

```sql
SELECT p.pack_id, p.pack_version, p.title, p.opens_at, p.closes_at,
       count(s.handle)                                     AS active_players,
       COALESCE(round(avg(s.server_score)::numeric, 1), 0) AS avg_score
FROM pack p
LEFT JOIN submission s
  ON s.pack_id = p.pack_id AND s.pack_version = p.pack_version
GROUP BY p.pack_id, p.pack_version, p.title, p.opens_at, p.closes_at
ORDER BY p.opens_at;
```

**Week-over-week retention** — share of week N players who also played week N+1.

A "week" is a `pack_id`. A pack can be re-published as a later `pack_version`, so we
collapse to the canonical (latest) version per `pack_id` before numbering — otherwise
v1→v2 of the same pack would register as a bogus, near-100% retention step (MCG-186). A
handle is active that week if it submitted against *any* version of the pack. The
`pack_id` tie-break makes the numbering deterministic when two packs share `opens_at`.

```sql
WITH ordered AS (
    SELECT pack_id, title,
           row_number() OVER (ORDER BY opens_at, pack_id) AS wk
    FROM (
        SELECT DISTINCT ON (pack_id) pack_id, title, opens_at
        FROM pack
        ORDER BY pack_id, pack_version DESC
    ) canonical
),
played AS (
    SELECT DISTINCT o.wk, s.handle
    FROM submission s
    JOIN ordered o ON o.pack_id = s.pack_id
)
SELECT a.pack_id AS from_pack, b.pack_id AS to_pack,
       count(DISTINCT pa.handle)                                        AS base,
       count(DISTINCT pb.handle)                                        AS retained,
       round(100.0 * count(DISTINCT pb.handle)
             / NULLIF(count(DISTINCT pa.handle), 0), 1)                 AS retention_pct
FROM ordered a
JOIN ordered b ON b.wk = a.wk + 1
LEFT JOIN played pa ON pa.wk = a.wk
LEFT JOIN played pb ON pb.wk = b.wk AND pb.handle = pa.handle
GROUP BY a.wk, a.pack_id, b.pack_id
ORDER BY a.wk;
```

`active_players` is your true weekly MAU — the number the revenue model runs on.
Follow-ons (admin dashboard, conversion funnel) are MCG-184 / MCG-185.
