# Non-sensitive connection coordinates — safe to surface for the deploy pipeline
# (MCG-55) to assemble per-step config. The password and full DSN are sensitive.

output "database_host" {
  description = "Public host of the managed PostgreSQL instance."
  value       = scaleway_rdb_instance.main.endpoint_ip
}

output "database_port" {
  description = "PostgreSQL port on the public endpoint."
  value       = scaleway_rdb_instance.main.endpoint_port
}

output "database_name" {
  value = scaleway_rdb_database.main.name
}

output "database_app_user" {
  value = scaleway_rdb_user.app.name
}

output "database_app_password" {
  description = "App-role password. Sensitive — never committed; fed to the service/migrations as a secret."
  sensitive   = true
  value       = random_password.app.result
}

# The DSN the Ktor service (MCG-54) and migrations runner (MCG-52) connect with.
# sslmode=require — Scaleway RDB enforces TLS on the public endpoint.
output "database_dsn" {
  description = "App-role PostgreSQL DSN. Sensitive — surfaced only as a TF output, never committed."
  sensitive   = true
  value = format(
    "postgresql://%s:%s@%s:%d/%s?sslmode=require",
    scaleway_rdb_user.app.name,
    random_password.app.result,
    scaleway_rdb_instance.main.endpoint_ip,
    scaleway_rdb_instance.main.endpoint_port,
    scaleway_rdb_database.main.name,
  )
}
