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
  password is one of its API secret keys (`var.db_application_id` / `var.db_secret_key`),
  supplied at deploy and surfaced only via the **sensitive** `database_dsn` / `database_url`
  outputs — never committed.
- **MCG-53** — `service.tf`: the Container Registry namespace + Serverless Container
  running the Ktor image; the DB connection is injected as `secret_environment_variables`.

## Credentials

Provider auth comes from the environment, never the repo:

```
export SCW_ACCESS_KEY=…      # matchcut-terraform scoped key
export SCW_SECRET_KEY=…
# Serverless SQL connection password (an API secret key of db_application_id):
export TF_VAR_db_secret_key=…   # at deploy only; never committed
```

The `matchcut-terraform` IAM application (`02b3a7da-…`) holds, project-scoped to
MatchCut: `ObjectStorageFullAccess` (pack bucket), `ContainerRegistryFullAccess` +
`ContainersFullAccess` (the service), and **`ServerlessSQLDatabaseFullAccess`** (the DB —
also the principal whose id is the DB username). Add new permission sets to its `MatchCut`
policy as resources are added — they fail at *apply*, not *plan*. (The leftover
`RelationalDatabasesFullAccess` rule from MCG-51 is now unused — harmless; remove if
tidying.)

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
