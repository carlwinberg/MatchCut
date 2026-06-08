# Match Cut — backend deployment

The score backend (Ktor service + managed Postgres) ships to **Scaleway, fr-par
(EU)** via the `deploy` GitHub Actions workflow (`.github/workflows/deploy.yml`,
MCG-55), which ties together the infrastructure (MCG-51/53), the schema migrations
(MCG-52), and the service (MCG-54).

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
`RelationalDatabases`, `ContainerRegistry`, and `Containers` FullAccess. Mint a
fresh key for the deploy pipeline (keep it separate from the pack-publish key):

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
   1. **Phase-1 apply** — registry namespace + Postgres (instance, db, app role,
      privilege, ACL). Targeted; a no-op on later deploys.
   2. **Build + push** the service image to the Scaleway registry, tagged with the
      commit SHA (immutable).
   3. **Migrate** — runs `:server:migrate` (Flyway, MCG-52) against the managed
      Postgres as the app role.
   4. **Phase-2 apply** — rolls the serverless container onto the pushed image tag.
   5. **Smoke test** — `GET /health` and `GET /ready` over the public HTTPS
      endpoint (with retries for the JVM cold start). A green run means both pass.

## State

Terraform state for the backend is currently **local** (gitignored), separate from
the pack bucket's state. For the CI apply to persist state across runs, migrate to
a remote backend (Scaleway Object Storage, S3-compatible) — tracked as a follow-up;
until then, run deploys from a single consistent checkout/state.

## Notes / follow-ups

- The Postgres ACL currently allows `0.0.0.0/0` (TLS-only endpoint + a 32-char
  generated password). Tightening to a Scaleway Private Network between the
  container and the DB is a hardening follow-up.
- `min_scale = 0` means a JVM cold start on the first request after idle; fine for
  a weekly board, revisit if it bites.
