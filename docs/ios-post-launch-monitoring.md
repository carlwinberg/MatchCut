# Match Cut — iOS post-launch monitoring (MCG-214)

How to watch the iOS release is healthy after it goes public (MCG-199). This is a
runbook to follow once the app is live — nothing here required new code; App Store
Connect's analytics, crash reporting, and reviews are automatic for any shipped app.
Mirrors the intent of [`metrics.md`](metrics.md) (in-app engagement) and
`android-release.md`'s Play-side equivalent, but for the store-facing signals Play
Console / App Store Connect collect that the backend can't see.

## App Store Connect Analytics

`Apps → Match Cut → Analytics` (top nav). Check in the first 24–48h after release,
then weekly:

- **Impressions → Product Page Views → App Units** — the acquisition funnel. A big
  impressions-to-view drop points at the icon/screenshots; a view-to-install drop
  points at the listing copy or price (should be none — app is free).
- **Sessions / Retention** — day-1/7/28 retention tiles. Compare loosely against the
  Play numbers in `metrics.md`'s `cohorts`/retention queries — they measure different
  things (store re-opens vs. actually playing a weekly pack) but a big divergence is
  worth a look.
- **Crashes** tile on the same Analytics page — a first, coarse crash-rate signal
  before drilling into Xcode Organizer below.

No setup required; this data is automatic once the app has any usage.

## Crash reports — Xcode Organizer

`Xcode → Window → Organizer → Crashes` (select the Match Cut app). Apple collects
symbolicated crash logs from users who opted in to share diagnostics with developers
— no crash-reporting SDK is integrated (deliberate: `metrics.md` calls out "no
third-party analytics SDK", same reasoning applies to crash reporting — Apple's own
pipeline covers this without adding a dependency or another vendor's data collection).

- Check within the first 48h of release, then weekly.
- Crashes are grouped by symbolicated stack trace with a device/OS-version breakdown.
  A spike specific to one iOS version or device class is the first thing to check.
- **MetricKit** (`MXMetricManager`) would give in-app hooks for crash/hang diagnostics
  without waiting for Xcode Organizer's data (which lags a few days). Not integrated —
  worth revisiting only if Organizer's data proves too sparse or too delayed to react
  to; it's a real code change (a `MXMetricManagerSubscriber`), not a config toggle, so
  it's a separate follow-up ticket rather than bundled into this one.

## Ratings & Reviews

`Apps → Match Cut → App Store → Ratings and Reviews` in App Store Connect (same
section already touched for MCG-195/211). Process:

1. Check weekly (daily for the first two weeks post-launch).
2. Respond to reviews that report a concrete bug or point at something fixable —
   App Store review responses are public and versioned; a reply shows up attached to
   that review.
3. A 1-star cluster mentioning the same specific issue (a crash, a specific pack not
   loading, login confusion) is a stronger signal than the aggregate star rating —
   look for repeated concrete complaints over the number itself.
4. No auto-response tooling; this is a manual weekly check, same posture as the
   Android listing (`play-listing.md` doesn't have Play review automation either).

## What "healthy" looks like in the first two weeks

Rough bar to sanity-check against, not a hard SLO:

- Crash-free sessions comparable to the Android app's Play Vitals (check Play Console
  → Quality → Android vitals for the current Android number as the baseline).
- No single crash signature dominating Organizer's top crashes list.
- No repeated concrete (non-rating-only) complaint in reviews about a broken core
  flow (can't play, leaderboard never loads, name entry stuck).

If any of these look off, the diagnosis path is: Analytics tile → Organizer crash
group → (if backend-side) `metrics.md`'s admin dashboard/SQL → reviews for user-facing
symptoms matching what the data shows.
