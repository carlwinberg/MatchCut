# Match Cut — backend deployment

The score backend (Ktor service + **Scaleway Serverless SQL Database**, MCG-67)
ships to **Scaleway, fr-par (EU)**. `.github/workflows/deploy.yml` (MCG-55) encodes
the recipe — build image → push → migrate → terraform apply → smoke-test.

> **GitHub Actions is unavailable for this repo** (the account isn't upgraded), so
> the deploy is **run locally** from the dev machine using the `scw` admin /
> `matchcut-terraform` credentials — same steps as the workflow below. The local
> runbook lives in **MCG-68**. The CI sections here apply only if Actions is ever
> restored.

This is the **dynamic** surface. The static weekly packs ship separately from the
content repo to the `matchcut-packs` bucket — unrelated pipeline, unrelated creds.

## Safety model

- **`terraform apply` never runs unattended.** The mutating `deploy` job runs only
  on `workflow_dispatch`, only when the `confirm` input is exactly `deploy`, and
  only after an **in-workflow manual approval** (an approval issue you comment on).
  Required-reviewers on a GitHub Environment aren't available for private repos on
  the current plan, so the issue-comment approval is the gate.
- **Pull requests** that touch `infra/` or `server/` get a **read-only**
  `terraform plan` (the `plan` job) — no apply path.
- **EU only** — region is pinned to `fr-par`; everything lands in the MatchCut
  Scaleway project (`75af3548-…`), never SpectraQC's.

## One-time setup (repo owner)

These require **admin on `swordstream/MatchCut`** and **Scaleway IAM admin** — do
them as the repo owner (`swordstreamuser`).

### 1. Mint a `matchcut-terraform` API key

The CI identity is the existing `matchcut-terraform` IAM application
(`02b3a7da-…`), already granted, project-scoped to MatchCut: `ObjectStorage`,
`ServerlessSQLDatabase`, `ContainerRegistry`, and `Containers` FullAccess (the
`RelationalDatabases` grant from MCG-51 is now unused). Its application id is also
the Serverless SQL connection username. Mint a fresh key for the deploy (keep it
separate from the pack-publish key); the same secret key is the DB password
(`TF_VAR_db_secret_key`):

```bash
scw iam api-key create application-id=02b3a7da-50b2-4887-bdcf-dafb289aab85 \
  description="MatchCut deploy CI" -o json
# -> capture access_key and secret_key (secret_key is shown ONCE)
```

### 2. Set the repo secrets

```bash
gh secret set SCW_TF_ACCESS_KEY -R swordstream/MatchCut   # paste access_key
gh secret set SCW_TF_SECRET_KEY -R swordstream/MatchCut   # paste secret_key
```

These are **separate** from the `matchcut-content` pack-publish creds
(`SCW_ACCESS_KEY` / `SCW_SECRET_KEY`).

### 3. Approver

The manual-approval step lists `swordstreamuser` as the approver. Adjust the
`approvers:` field in `deploy.yml` if a different GitHub account should approve.
The approver must have write access and comment on the approval issue.

### 4. (Recommended) `production` environment

Create a `production` Environment on the repo and restrict its deployment branches
to `main`, so a dispatch can only deploy from `main`. (The manual-approval step is
the functional gate regardless.)

## Running a deploy

1. Actions → **deploy** → **Run workflow** (from `main`), type `deploy` in the
   confirm box.
2. The run opens an **approval issue** and waits. Comment **`approved`** to
   proceed (or `denied` to cancel).
3. The job then, in order:
   1. **Phase-1 apply** — registry namespace + the Serverless SQL database. Targeted;
      a no-op on later deploys.
   2. **Build + push** the service image to the Scaleway registry, tagged with the
      commit SHA (immutable).
   3. **Migrate** — runs `:server:migrate` (Flyway, MCG-52) against the Serverless SQL
      DB, authenticated with the IAM creds (username = `db_application_id`, password =
      `TF_VAR_db_secret_key`).
   4. **Phase-2 apply** — rolls the serverless container onto the pushed image tag.
   5. **Smoke test** — `GET /health` and `GET /ready` over the public HTTPS
      endpoint (with retries for the JVM cold start). A green run means both pass.

## Live deployment (MCG-68, 2026-06-09)

Deployed locally from the dev machine (CI unavailable). Live:

- Service: `https://matchcutc9568828-matchcut-server.functions.fnc.fr-par.scw.cloud`
  — `/health` + `/ready` 200; a real device-key submit → re-score → leaderboard read
  verified end-to-end.
- The container **self-migrates on boot** (`MIGRATE_ON_START`) because the Serverless
  SQL endpoint is only reachable from inside Scaleway, not from a deploy host.

**Teardown** (stops all charges): from `infra/` on this machine, with the
matchcut-terraform creds + `TF_VAR_db_secret_key` set,
`terraform destroy`.

## State

Terraform state for the backend is **local** on the dev machine (`infra/`,
gitignored) — so re-applies + `terraform destroy` must run from here. A remote
backend (Scaleway Object Storage, S3-compatible) is the follow-up for multi-machine
ops.

## Notes / follow-ups

- **Serverless SQL is PostgreSQL wire-compatible**, accessed over a TLS public
  endpoint with IAM auth (no ACL / private network to manage). Confirm at first
  deploy that Flyway's migration lock + the schema apply cleanly (any
  serverless-engine compatibility quirk surfaces at the first `:server:migrate`).
- `min_cpu = 0` on the DB and `min_scale = 0` on the container both mean a cold
  start on the first request after idle; fine for a weekly board, revisit if it bites.
