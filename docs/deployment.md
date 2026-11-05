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
- **Pull requests** that touch `infra/` or `server/` get a **keyless**
  `terraform fmt -check` + `validate` (the `plan` job) — no credentials, no state,
  no apply path. Run `terraform plan` locally before dispatching (WBG-624: a plan
  in CI runs the PR's provider/module code, and the state holds the runtime DB
  password, so even a read-only key there is a leak).
- **EU only** — region is pinned to `fr-par`; everything lands in the MatchCut
  Scaleway project (`75af3548-…`), never SpectraQC's.

## One-time setup (repo owner)

These require **admin on `swordstream/MatchCut`** and **Scaleway IAM admin** — do
them as the repo owner (`swordstreamuser`).

### 1. Mint a `matchcut-terraform` API key (provisioning)

The CI identity is the existing `matchcut-terraform` IAM application
(`02b3a7da-…`), project-scoped to MatchCut: `ServerlessSQLDatabase`,
`ContainerRegistry`, and `Containers` FullAccess (the `RelationalDatabases` grant
from MCG-51 is now unused). This identity **provisions** infra only — since MCG-76
it is **no longer the runtime DB credential**. Mint a fresh key for the deploy:

```bash
scw iam api-key create application-id=02b3a7da-50b2-4887-bdcf-dafb289aab85 \
  description="MatchCut deploy CI" -o json
# -> capture access_key and secret_key (secret_key is shown ONCE)
```

### 1b. Create the `matchcut-runtime` identity + its DB key (MCG-76)

The container connects to Serverless SQL as a **dedicated least-privilege**
application (`matchcut-runtime`, `infra/iam/`) — only `ServerlessSQLDatabaseReadWrite`
on the MatchCut project — so a container compromise can't reach the infra-admin /
pack-publish surfaces. `matchcut-terraform` (the CI key) has no IAM-management rights
and must not get them (WBG-506), so the application + policy live in a separate
Terraform root, `infra/iam/`, applied by hand with an **IAM-capable admin identity**:

```bash
# As an IAM-admin identity:
scw iam application create name=matchcut-runtime \
  description="MatchCut score container runtime — Serverless SQL only (MCG-76)" -o json
# -> APP_ID
scw iam policy create name=matchcut-runtime-sql application-id=$APP_ID \
  rules.0.project-ids.0=75af3548-f2d7-4a8b-a15c-357959a54360 \
  rules.0.permission-set-names.0=ServerlessSQLDatabaseReadWrite

cd infra/iam
terraform import scaleway_iam_application.runtime $APP_ID
terraform import scaleway_iam_policy.runtime_sql <policy-id>
# then set var.runtime_application_id in infra/variables.tf to $APP_ID

# The DB password is an API key of THIS application (NOT matchcut-terraform):
scw iam api-key create application-id=$APP_ID description="MatchCut DB (runtime)" -o json
# -> capture secret_key (shown ONCE) → TF_VAR_db_secret_key
```

### 2. Set the repo secrets

```bash
gh secret set SCW_TF_ACCESS_KEY -R swordstream/MatchCut   # paste matchcut-terraform access_key
gh secret set SCW_TF_SECRET_KEY -R swordstream/MatchCut   # paste matchcut-terraform secret_key
```

These are **separate** from the `matchcut-content` pack-publish creds
(`SCW_ACCESS_KEY` / `SCW_SECRET_KEY`) and from the `matchcut-runtime` DB key
(`TF_VAR_db_secret_key`, set at deploy).

### 3. Approver

The manual-approval step lists `carl` (the forge account) as the approver. Adjust the
`approvers:` field in `deploy.yml` if a different forge account should approve.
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
      DB **as the `matchcut-terraform` identity** (role_admin, the schema/table owner),
      from the deploy host. This is a SEPARATE admin step: the runtime container does
      NOT self-migrate (`MIGRATE_ON_START=false`). The container authenticates as the
      least-privilege `matchcut-runtime` app, which maps to the shared `role_readwrite`
      Postgres role — full DML but no `CREATE` on schema `public`, so it cannot run
      Flyway (MCG-76). The Serverless SQL endpoint is reachable over its public TLS
      endpoint, so this migrate runs fine from CI / the deploy machine.
   4. **Phase-2 apply** — rolls the serverless container onto the pushed image tag.
   5. **Smoke test** — `GET /health` and `GET /ready` over the public HTTPS
      endpoint (with retries for the JVM cold start). A green run means both pass.

## Live deployment (MCG-68, 2026-06-09)

Deployed locally from the dev machine (CI unavailable). Live:

- Service: `https://matchcutc9568828-matchcut-server.functions.fnc.fr-par.scw.cloud`
  — `/health` + `/ready` 200; a real device-key submit → re-score → leaderboard read
  verified end-to-end.
- Original MCG-68 deploy had the container self-migrate (`MIGRATE_ON_START=true`) as
  `matchcut-terraform`. **Superseded by MCG-76 (2026-06-11):** the container now runs
  as the least-privilege `matchcut-runtime` (`role_readwrite`, DML-only) with
  `MIGRATE_ON_START=false`; migrations run as a separate `matchcut-terraform` admin
  step. The "endpoint only reachable from inside Scaleway" claim was about the retired
  managed Postgres (MCG-51) — the Serverless SQL endpoint (`*.pg.sdb.fr-par.scw.cloud`)
  has a public IAM-auth TLS endpoint reachable from the deploy host.

> ⚠️ **Every `terraform apply` on this state MUST set both `TF_VAR_server_image_tag=<sha>`
> and `TF_VAR_db_secret_key=<matchcut-runtime key>`** — even a `-target` on something
> else (e.g. the custom domain). The container's `secret_environment_variables` is
> write-only, so the container always shows a diff and gets re-applied; without those
> vars it resets to `image :latest` (doesn't exist) + empty DB password and goes
> unhealthy. (The live revision keeps serving, but the desired state is broken until
> re-applied with the right values.) The runtime DB key is at
> `~/.config/matchcut/runtime-db-key` on the dev machine.

**Custom domain (MCG-69):** the score API is fronted by `api.matchcutgame.app`
(`scaleway_container_domain.api`), a stable CNAME → the container, with an
auto-provisioned Let's Encrypt cert. The client targets this, not the raw function URL.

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
