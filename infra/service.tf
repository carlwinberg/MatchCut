# Match Cut — the dynamic score service (MCG-53).
#
# Packages the :server Ktor app (server/Dockerfile) and runs it on Scaleway
# Serverless Containers in fr-par (EU). This is the DYNAMIC surface — distinct from
# the static pack bucket (MCG-4, in matchcut-content/infra). The image is built +
# pushed by the deploy pipeline (MCG-55) before `terraform apply`.

# Container Registry namespace the image is pushed to.
resource "scaleway_registry_namespace" "main" {
  name       = "matchcut"
  region     = var.region
  project_id = var.project_id
  is_public  = false
}

# Serverless Containers namespace.
resource "scaleway_container_namespace" "main" {
  name       = "matchcut"
  region     = var.region
  project_id = var.project_id
}

resource "scaleway_container" "server" {
  name         = "matchcut-server"
  namespace_id = scaleway_container_namespace.main.id

  registry_image = "${scaleway_registry_namespace.main.endpoint}/matchcut-server:${var.server_image_tag}"
  port           = 8080

  # Low-traffic weekly board: scale to zero when idle (cost only on use), cap small.
  # Trade-off: a JVM cold start on scale-from-zero adds a few seconds to the first
  # request after idle — acceptable for a weekly leaderboard; revisit if it bites.
  min_scale = 0
  max_scale = 2

  cpu_limit    = 500  # mvCPU
  memory_limit = 1024 # MB — headroom for the JVM (Netty + Flyway + JDBC).

  privacy     = "public"     # /health must be reachable unauthenticated.
  protocol    = "http1"
  http_option = "redirected" # force HTTPS (redirect http -> https).
  deploy      = true

  # The Serverless SQL endpoint is only reachable from inside Scaleway, so the
  # container self-migrates on boot (idempotent) rather than from the deploy host.
  environment_variables = {
    MIGRATE_ON_START = "true"
  }

  # The Serverless SQL connection (MCG-67), injected as runtime secrets — never
  # baked into the image. The service reads DATABASE_URL/USER/PASSWORD (MCG-54).
  #
  # MCG-76 INTENT: connect as the least-privilege `matchcut-runtime` application
  # (scaleway_iam_application.runtime.id). DEFERRED — the existing schema is owned
  # by the `matchcut-terraform` Postgres role, and `matchcut-runtime` (despite the
  # ServerlessSQLDatabaseReadWrite IAM grant) has no Postgres-level access to those
  # objects, so the boot Flyway migration fails. Switching requires a one-time in-DB
  # GRANT/ownership step run from inside Scaleway (the SQL endpoint isn't reachable
  # from a deploy host). Until that lands, connect as `matchcut-terraform` (the
  # schema owner). Password is a NON-leaked matchcut-terraform key (TF_VAR_db_secret_key).
  secret_environment_variables = {
    DATABASE_URL      = local.jdbc_url
    DATABASE_USER     = var.db_app_user
    DATABASE_PASSWORD = var.db_secret_key
  }
}

output "service_url" {
  description = "Public HTTPS base URL of the score service."
  value       = "https://${scaleway_container.server.domain_name}"
}

output "service_health_url" {
  description = "Health endpoint — should return 200 over HTTPS once deployed."
  value       = "https://${scaleway_container.server.domain_name}/health"
}

output "registry_endpoint" {
  description = "Container Registry endpoint the deploy pipeline (MCG-55) pushes the image to."
  value       = scaleway_registry_namespace.main.endpoint
}
