# Connection coordinates for the deploy (migrations + the container's secret env).
# The Serverless SQL DB has no DB-managed password — auth is IAM (username = the
# application id, password = its API secret key). The username is the dedicated
# least-privilege matchcut-runtime application (iam.tf, MCG-76); the password is an
# API key minted for it out-of-band and passed in as var.db_secret_key.

output "database_endpoint" {
  description = "Raw Serverless SQL endpoint (libpq connection string, no credentials)."
  value       = scaleway_sdb_sql_database.main.endpoint
}

output "database_url" {
  description = "JDBC URL for the server (Flyway + Hikari). Credentials are passed separately."
  value       = local.jdbc_url
}

output "runtime_application_id" {
  description = "Id of the matchcut-runtime IAM application (MCG-76) — mint the DB API key against THIS application, not matchcut-terraform."
  value       = scaleway_iam_application.runtime.id
}

output "database_app_user" {
  description = "Serverless SQL connection username = the matchcut-runtime IAM application id (MCG-76)."
  value       = scaleway_iam_application.runtime.id
}

output "database_app_password" {
  description = "Serverless SQL connection password = the matchcut-runtime API secret key. Sensitive; never committed."
  sensitive   = true
  value       = var.db_secret_key
}

# Full libpq DSN, for reference / psql. Sensitive — embeds the secret key.
output "database_dsn" {
  description = "libpq DSN (postgresql://user:key@host/db?sslmode=require). Sensitive."
  sensitive   = true
  value       = "postgresql://${scaleway_iam_application.runtime.id}:${var.db_secret_key}@${local.sdb_host_path}?sslmode=require"
}
