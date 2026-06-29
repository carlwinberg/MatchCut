package com.swordstream.matchcut.server.config

/**
 * Service configuration, sourced from the environment / Scaleway secrets (MCG-54).
 * Nothing here is ever committed — the deploy pipeline (MCG-55) injects the DB DSN
 * and credentials as secret environment variables on the container.
 */
data class AppConfig(
    val databaseUrl: String,
    val databaseUser: String?,
    val databasePassword: String?,
    val port: Int,
    /** Base URL of the pack-delivery bucket; manifest at <base>/manifest.json (MCG-57). */
    val packBaseUrl: String,
    /** Bearer token guarding the admin metrics endpoint (MCG-183). Null = the /admin
     *  route is not installed at all, so metrics are never exposed by default. */
    val adminToken: String? = null,
) {
    companion object {
        const val DEFAULT_PACK_BASE_URL = "https://matchcut-packs.s3.fr-par.scw.cloud/"

        /** Read config from [env] (defaults to the process environment). */
        fun fromEnv(env: (String) -> String? = System::getenv): AppConfig {
            val url = env("DATABASE_URL")
                ?: error("DATABASE_URL not set (expected a jdbc:postgresql://… URL)")
            return AppConfig(
                databaseUrl = url,
                databaseUser = env("DATABASE_USER"),
                databasePassword = env("DATABASE_PASSWORD"),
                port = env("PORT")?.toInt() ?: 8080,
                packBaseUrl = (env("PACK_BASE_URL") ?: DEFAULT_PACK_BASE_URL).ensureTrailingSlash(),
                adminToken = env("ADMIN_TOKEN")?.takeIf { it.isNotBlank() },
            )
        }

        private fun String.ensureTrailingSlash() = if (endsWith("/")) this else "$this/"
    }
}
