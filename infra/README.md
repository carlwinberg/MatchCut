# Match Cut — backend infrastructure (`infra/`)

Terraform for the Match Cut backend (epic **MCG-9**): managed PostgreSQL, the
containerised Ktor service, and its registry — all in the **MatchCut Scaleway
project** (`75af3548-…`), region `fr-par` (EU-native invariant). This is a separate
Terraform state from the pack-delivery bucket, which lives in
`matchcut-content/infra/` and is never touched here.

## What's here

- **MCG-51** — `main.tf` / `variables.tf` / `outputs.tf`: a managed PostgreSQL
  instance (`scaleway_rdb_instance`), the `matchcut` database, and a least-privilege
  application role (`matchcut_app`, non-admin). Admin and app passwords are generated
  (`random_password`) and only ever leave Terraform via the **sensitive** `database_dsn`
  output — never committed.

## Credentials

Provider auth comes from the environment, never the repo:

```
export SCW_ACCESS_KEY=…      # matchcut-terraform scoped key
export SCW_SECRET_KEY=…
```

The `matchcut-terraform` IAM application (`02b3a7da-…`) holds, project-scoped to
MatchCut: `ObjectStorageFullAccess` (pack bucket) **and** `RelationalDatabasesFullAccess`
(this story). Add new permission sets to its `MatchCut` policy as resources are added —
they fail at *apply*, not *plan*.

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
