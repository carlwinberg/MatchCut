# ADR 0001 — Backend lives alongside the app (monorepo)

- Status: Accepted (2026-06-08)
- Context: MCG-24 (Project scaffold → backend service skeleton)

## Decision

The v1 backend (Ktor service) lives **in this repo** (`swordstream/MatchCut`) as a
`:server` Gradle module, **not** in a standalone repository.

## Why

The deciding factor named in the design is **sharing kotlinx.serialization models**.
The leaderboard is a "soft board": the client submits its answers + timing sequence and
the server re-scores them against the pack key (MCG-11). Client and server therefore
exchange the *same* wire types, and getting them out of sync silently breaks scoring.

- **Monorepo** lets those wire DTOs live in one small, platform-agnostic `:protocol`
  module that both the KMP client (`:shared`) and the JVM `:server` depend on — so the
  payload contract is enforced at **compile time**, in lockstep.
- **Standalone** would require publishing the models as an artifact or vendoring a copy —
  reintroducing exactly the "fork / drift" failure mode the project avoids elsewhere
  (cf. the UMDP canonical-vs-consumer-copy lesson).

## Consequences

- A `:protocol` multiplatform module (kotlinx.serialization DTOs only — no UI/Android/SQL
  deps) is introduced when the first cross-tier DTO is needed, i.e. **MCG-11**. It is not
  created speculatively now; `:server` currently shares nothing but the build.
- **CI is path-filtered** so the app jobs (Android + the 10×-billed macOS iOS compile) do
  **not** run on backend-only changes, and the server job (MCG-25) does not run on
  app-only changes. Co-location must not impose the iOS cost on backend work.
- Deployment stays independent: the app ships to Play; the server deploys to Scaleway EU
  (MCG-9). Same repo ≠ same release.

## Out of scope

No infrastructure (Scaleway, Postgres, Terraform) — that is MCG-9. Match Cut has **no
infra provisioned yet**; this is unrelated to SpectraQC's separate Scaleway migration.
