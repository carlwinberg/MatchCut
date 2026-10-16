# Match Cut — dedicated runtime identity for the score container (MCG-76).
#
# Before MCG-76 the public-facing container connected to the database with the
# `matchcut-terraform` application's key — the SAME identity that provisions all
# infra (registry, containers, Serverless SQL) and publishes the pack bucket. A
# single container compromise (RCE, SSRF, leaked env) therefore exposed an
# org-admin-equivalent key: rewrite/destroy infra, poison the public pack bucket,
# read/alter the DB. This splits out a dedicated runtime service account whose ONLY
# permission is Serverless SQL access on the MatchCut project — shrinking the blast
# radius of a front-end compromise to the database alone.
#
# Permission set — ServerlessSQLDatabaseDataReadWrite (DML only; the runtime does no
# DDL — migrations run as matchcut-terraform, below). In Scaleway Serverless SQL, IAM
# permission sets map to a small set of SHARED Postgres roles (role_readonly,
# role_readwrite, role_admin, …), NOT a per-application role; this app authenticates
# as `role_readwrite`: full DML on the schema's objects, but NO CREATE on schema
# `public` (owned by pg_database_owner — not even the FullAccess `role_admin` can
# grant CREATE there). So the runtime CANNOT run Flyway. Migrations run as a SEPARATE
# admin step using the matchcut-terraform identity (role_admin, the table owner) — the
# container has MIGRATE_ON_START=false (service.tf). Same model as the SpectraQC
# runtime DB account. We deliberately do NOT grant FullAccess (role_admin) — that
# admin/provisioning blast radius is exactly what this ticket removes.
#
# Managed in this separate root, applied by hand with an IAM-admin key (WBG-506):
# see main.tf. The API key is NOT managed here: Scaleway returns the secret only
# once at creation, so it can't be imported without rotating. Mint a key for
# THIS application out-of-band and supply it to the CI root as
# TF_VAR_db_secret_key.

resource "scaleway_iam_application" "runtime" {
  name        = "matchcut-runtime"
  description = "Runtime service account for the MatchCut score container — Serverless SQL only (MCG-76)"
}

resource "scaleway_iam_policy" "runtime_sql" {
  name           = "matchcut-runtime-sql"
  description    = "Serverless SQL read/write (role_readwrite, DML) on the MatchCut project — the score container's runtime DB access (MCG-76). Migrations run separately as matchcut-terraform."
  application_id = scaleway_iam_application.runtime.id

  rule {
    project_ids          = [var.project_id]
    permission_set_names = ["ServerlessSQLDatabaseDataReadWrite"]
  }
}
