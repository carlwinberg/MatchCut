# Connection coordinates for the deploy (migrations + the container's secret env).
# The Serverless SQL DB has no DB-managed password — auth is IAM (username = the
# application id, password = its API secret key), so the credentials are inputs
# (var.db_application_id / var.db_secret_key), not generated here.

output "database_endpoint" {
  description = "Raw Serverless SQL endpoint (libpq connection string, no credentials)."
  value       = scaleway_sdb_sql_database.main.endpoint
}

output "database_url" {
  description = "JDBC URL for the server (Flyway + Hikari). Credentials are passed separately."
  value       = local.jdbc_url
}

output "database_app_user" {
  description = "Serverless SQL connection username = the IAM application id."
  value       = var.db_application_id
}

output "database_app_password" {
  description = "Serverless SQL connection password = the IAM API secret key. Sensitive; never committed."
  sensitive   = true
  value       = var.db_secret_key
}

# Full libpq DSN, for reference / psql. Sensitive — embeds the secret key.
output "database_dsn" {
  description = "libpq DSN (postgresql://user:key@host/db?sslmode=require). Sensitive."
  sensitive   = true
  value       = "postgresql://${var.db_application_id}:${var.db_secret_key}@${local.sdb_host_path}?sslmode=require"
}
