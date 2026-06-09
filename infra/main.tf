# Match Cut — backend infrastructure (epic MCG-9).
#
# MCG-67: Scaleway Serverless SQL Database for the authoritative score/leaderboard
# store — scale-to-zero, pay-per-use (replaces the always-on managed PostgreSQL from
# MCG-51 to cut idle cost). PostgreSQL wire-compatible, so the schema, Flyway
# migrations and queries are unchanged; only the resource + the IAM-based connection
# differ.
#
# Lives in the MatchCut Scaleway PROJECT (75af3548-…) inside the shared Swordstream
# org — NEVER the SpectraQC project. EU-native invariant: region fr-par.
# Credentials come from the environment, never the repo:
#   SCW_ACCESS_KEY, SCW_SECRET_KEY   (the matchcut-terraform scoped key)
#
# State is local + gitignored for now; durable remote state is a follow-up. Separate
# state dir from the pack bucket (matchcut-content/infra) — the two never share state.

terraform {
  required_version = ">= 1.5"
  required_providers {
    scaleway = {
      source  = "scaleway/scaleway"
      version = "~> 2.0"
    }
  }
}

provider "scaleway" {
  region          = var.region
  project_id      = var.project_id
  organization_id = var.organization_id # org-scoped IAM resources in iam.tf (MCG-76)
  # access_key / secret_key from SCW_ACCESS_KEY / SCW_SECRET_KEY env vars.
}

# --- Serverless SQL Database (MCG-67) ----------------------------------------

# min_cpu = 0 → scales to zero when idle (near-€0 at rest); max_cpu caps burst.
# Auth is IAM, not a DB password: the connection user is an IAM application id and
# the password is one of its API secret keys (supplied at deploy, never committed) —
# see the DSN assembly in outputs.tf.
resource "scaleway_sdb_sql_database" "main" {
  name       = var.db_name
  region     = var.region
  project_id = var.project_id
  min_cpu    = 0
  max_cpu    = var.db_max_cpu
}

locals {
  # The `endpoint` is a libpq URL: postgres[ql]://[creds@]HOST:PORT/DB[?params].
  # IAM creds are supplied separately, so strip any embedded creds + query string and
  # rebuild a clean JDBC URL (the server's Flyway runner + Hikari pool want jdbc:…).
  sdb_host_path = regex("://(?:[^@/]+@)?([^?]+)", scaleway_sdb_sql_database.main.endpoint)[0]
  jdbc_url      = "jdbc:postgresql://${local.sdb_host_path}?sslmode=require"
}
