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
# Permission set — ServerlessSQLDatabaseReadWrite: read/write data AND "edit table
# structure" (DDL). DDL is required because the container self-migrates on boot
# (MIGRATE_ON_START → Flyway), since the Serverless SQL endpoint is only reachable
# from inside Scaleway and a deploy host can't run the migration. We deliberately do
# NOT grant ServerlessSQLDatabaseFullAccess (which can create/drop whole databases)
# — DDL on the existing database is the ceiling the runtime needs. This is one notch
# above the SpectraQC runtime DB account (which uses the DML-only
# ServerlessSQLDatabaseDataReadWrite because it migrates as a separate admin step).
#
# IAM caveat (matches infra/terraform/iam.tf in SpectraQC): the `matchcut-terraform`
# CI/deploy identity does NOT hold IAM-management permissions, so it cannot create
# these resources at `terraform apply`. Create the application + policy once with an
# IAM-capable admin identity and import them, or apply with the org admin's creds —
# see docs/deployment.md. The API key is NOT managed here either: Scaleway returns
# the secret key only once at creation, so it can't be imported without rotating.
# Mint a key for THIS application out-of-band and supply it as TF_VAR_db_secret_key;
# the application id (the Serverless SQL username) is exported in outputs.tf.

resource "scaleway_iam_application" "runtime" {
  name        = "matchcut-runtime"
  description = "Runtime service account for the MatchCut score container — Serverless SQL only (MCG-76)"
}

resource "scaleway_iam_policy" "runtime_sql" {
  name           = "matchcut-runtime-sql"
  description    = "Serverless SQL read/write + DDL on the MatchCut project — the score container's boot migration + DML (MCG-76)"
  application_id = scaleway_iam_application.runtime.id

  rule {
    project_ids          = [var.project_id]
    permission_set_names = ["ServerlessSQLDatabaseReadWrite"]
  }
}
