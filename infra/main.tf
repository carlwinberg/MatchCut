# Match Cut — backend infrastructure (epic MCG-9).
#
# MCG-51: managed PostgreSQL for the authoritative score/leaderboard store.
#
# Lives in the MatchCut Scaleway PROJECT (75af3548-…) inside the shared Swordstream
# org — NEVER the SpectraQC project. EU-native invariant: region fr-par.
# Credentials come from the environment, never the repo:
#   SCW_ACCESS_KEY, SCW_SECRET_KEY   (the matchcut-terraform scoped key)
#
# State is local + gitignored for now; durable remote state for the gated CI apply
# is wired in MCG-55. This is a SEPARATE state dir from the pack bucket, which lives
# in the content repo (matchcut-content/infra) — the two never share state.

terraform {
  required_version = ">= 1.5"
  required_providers {
    scaleway = {
      source  = "scaleway/scaleway"
      version = "~> 2.0"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.6"
    }
  }
}

provider "scaleway" {
  region     = var.region
  project_id = var.project_id
  # access_key / secret_key from SCW_ACCESS_KEY / SCW_SECRET_KEY env vars.
}

# --- Managed PostgreSQL (MCG-51) ---------------------------------------------

# Passwords are generated, never authored, and only ever leave Terraform via the
# sensitive DSN output. `special = false` keeps them URL-safe so the DSN needs no
# percent-encoding downstream.
resource "random_password" "admin" {
  length  = 32
  special = false
}

resource "random_password" "app" {
  length  = 32
  special = false
}

resource "scaleway_rdb_instance" "main" {
  name          = "matchcut-db"
  region        = var.region
  project_id    = var.project_id
  engine        = var.pg_engine
  node_type     = var.db_node_type
  is_ha_cluster = false

  # Bootstrap admin role. The service does NOT use this — it connects as the
  # least-privilege app role below.
  user_name = var.db_admin_user
  password  = random_password.admin.result

  tags = ["matchcut", "backend", "leaderboard"]
}

resource "scaleway_rdb_database" "main" {
  instance_id = scaleway_rdb_instance.main.id
  name        = var.db_name
}

# Least-privilege application role — NOT admin. The Ktor service (MCG-54) and the
# migrations runner (MCG-52) both connect as this role.
resource "scaleway_rdb_user" "app" {
  instance_id = scaleway_rdb_instance.main.id
  name        = var.db_app_user
  password    = random_password.app.result
  is_admin    = false
}

# ALL privileges on the application database (includes CREATE, so migrations can
# build the schema) — but scoped to that one database, not instance-wide admin.
resource "scaleway_rdb_privilege" "app" {
  instance_id   = scaleway_rdb_instance.main.id
  user_name     = scaleway_rdb_user.app.name
  database_name = scaleway_rdb_database.main.name
  permission    = "all"
}

# RDB is closed to the public internet by default. The deploy runner (dynamic
# GitHub IPs) and the serverless container (dynamic egress) reach the DB over its
# TLS-only public endpoint, so allow it — protection rests on sslmode=require + the
# 32-char generated app password. Tighter Private-Network isolation is a follow-up.
resource "scaleway_rdb_acl" "main" {
  instance_id = scaleway_rdb_instance.main.id

  acl_rules {
    ip          = "0.0.0.0/0"
    description = "deploy runner + serverless container (public TLS endpoint)"
  }
}
