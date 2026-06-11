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

# DEPLOY FOOTGUN: secret_environment_variables is write-only, so Terraform can't read
# it back and this resource ALWAYS shows a diff — meaning *any* apply that includes it
# (even a `-target` on a dependent like the domain below) re-applies the container with
# whatever vars are set. ALWAYS pass BOTH `TF_VAR_server_image_tag=<sha>` and
# `TF_VAR_db_secret_key=<matchcut-runtime key>` on every apply, or it resets to the
# defaults (image `:latest`, empty password) and the container goes unhealthy. See
# docs/deployment.md.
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

  # The container does NOT self-migrate (MCG-76). It connects as the least-privilege
  # matchcut-runtime identity, which maps to the shared Scaleway `role_readwrite`
  # Postgres role — full DML, but NO CREATE on schema `public` (owned by
  # pg_database_owner; not even the FullAccess `role_admin` can grant it). So Flyway
  # cannot run as the runtime. Migrations run as a SEPARATE admin step using the
  # matchcut-terraform identity (role_admin, the table owner) — see docs/deployment.md.
  # The Serverless SQL endpoint IS reachable from the deploy host (the old
  # "intra-Scaleway only" assumption was about the retired managed PG, MCG-51), so
  # the admin migrate runs from CI/the deploy machine, not on container boot.
  environment_variables = {
    MIGRATE_ON_START = "false"
  }

  # The Serverless SQL connection (MCG-67/76), injected as runtime secrets — never
  # baked into the image. The service reads DATABASE_URL/USER/PASSWORD (MCG-54).
  # USER is the dedicated least-privilege matchcut-runtime application (role_readwrite,
  # DML only) — NOT the admin matchcut-terraform identity. PASSWORD is a matchcut-runtime
  # API key minted out-of-band (TF_VAR_db_secret_key).
  secret_environment_variables = {
    DATABASE_URL      = local.jdbc_url
    DATABASE_USER     = scaleway_iam_application.runtime.id
    DATABASE_PASSWORD = var.db_secret_key
  }
}

# Stable custom domain for the score API (MCG-69 Phase B) so the shipped client is
# not pinned to the auto-assigned function URL (whose namespace prefix changes if the
# container is recreated). Requires a DNS CNAME api.matchcutgame.app -> the container's
# domain_name; Scaleway auto-provisions a Let's Encrypt cert once the CNAME resolves.
resource "scaleway_container_domain" "api" {
  container_id = scaleway_container.server.id
  hostname     = "api.matchcutgame.app"
}

output "api_custom_url" {
  description = "Stable custom base URL of the score service (MCG-69)."
  value       = "https://${scaleway_container_domain.api.hostname}"
}

output "service_url" {
  description = "Public HTTPS base URL of the score service (auto-assigned function URL)."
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
