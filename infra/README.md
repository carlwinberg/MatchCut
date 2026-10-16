# Match Cut — backend infrastructure (`infra/`)

Terraform for the Match Cut backend (epic **MCG-9**): a Serverless SQL database, the
containerised Ktor service, and its registry — all in the **MatchCut Scaleway
project** (`75af3548-…`), region `fr-par` (EU-native invariant). This is a separate
Terraform state from the pack-delivery bucket, which lives in
`matchcut-content/infra/` and is never touched here.

## What's here

- **MCG-67** — `main.tf` / `variables.tf` / `outputs.tf`: a **Scaleway Serverless SQL
  Database** (`scaleway_sdb_sql_database`, `min_cpu = 0` → scale-to-zero, pay-per-use),
  replacing the always-on managed PostgreSQL from MCG-51 to cut idle cost. It's
  PostgreSQL wire-compatible, so the schema/migrations/queries are unchanged. **Auth is
  IAM, not a DB password**: the connection username is an IAM application id and the
  password is one of its API secret keys (the dedicated `matchcut-runtime` application
  from `iam.tf` + `var.db_secret_key`, MCG-76), supplied at deploy and surfaced only via
  the **sensitive** `database_dsn` / `database_url` outputs — never committed.
- **MCG-53** — `service.tf`: the Container Registry namespace + Serverless Container
  running the Ktor image; the DB connection is injected as `secret_environment_variables`.
- **MCG-76** — `iam.tf`: a dedicated **least-privilege runtime identity**
  (`matchcut-runtime`) whose only permission is Serverless SQL read/write+DDL on the
  MatchCut project. The public-facing container connects as this application instead of
  the admin `matchcut-terraform` identity, so a container compromise no longer exposes
  an infra-admin/pack-publish key.

## Credentials

Provider auth comes from the environment, never the repo:

```
export SCW_ACCESS_KEY=…      # matchcut-terraform scoped key (provisioning)
export SCW_SECRET_KEY=…
# Serverless SQL connection password — an API secret key of the matchcut-runtime
# application (iam.tf), NOT matchcut-terraform (MCG-76):
export TF_VAR_db_secret_key=…   # at deploy only; never committed
```

Two identities are involved (MCG-76 split them):

- **`matchcut-terraform`** (`02b3a7da-…`) — the **provisioning** identity. Holds,
  project-scoped to MatchCut: `ContainerRegistryFullAccess` + `ContainersFullAccess`
  (the service) and `ServerlessSQLDatabaseFullAccess` (to create the DB). Used only for
  `terraform apply`, never as a runtime credential. (The leftover
  `RelationalDatabasesFullAccess` rule from MCG-51 is unused — harmless; remove if tidying.
  The `ObjectStorageFullAccess` it held for the pack bucket belongs to the content repo's
  publisher identity, not this one.)
- **`matchcut-runtime`** (created in `iam.tf`) — the **runtime** identity the container
  connects as. Only `ServerlessSQLDatabaseReadWrite` on the MatchCut project. Mint the
  DB API key against THIS application (`terraform -chdir=infra/iam output -raw runtime_application_id`).

> **IAM lives in its own root: `infra/iam/` (WBG-506).** The `matchcut-runtime`
> application and its policy are applied **by hand with an IAM-admin key**, never by
> CI. `matchcut-terraform` (the CI key, a forge secret) holds **no IAM-management
> permission**, and must not: Scaleway's `IAMApplicationManager` can't be scoped to one
> application, so granting it to CI let a CI compromise mint keys for every
> application in the org. This root takes the application id as
> `var.runtime_application_id`. `cd infra/iam && terraform init && terraform plan`
> with the admin key (state bucket key `matchcut/iam/terraform.tfstate`).

## Usage

```
cd infra
terraform init
terraform validate
terraform plan           # read-only
```

`terraform apply` is **not** run by hand — it goes through the gated deploy workflow
(`workflow_dispatch`, main-only environment + in-workflow manual approval), wired in
**MCG-55**. State is local + gitignored for now; durable remote state for that CI apply
is part of MCG-55.

## Reading the DSN

```
terraform output -raw database_dsn
```
