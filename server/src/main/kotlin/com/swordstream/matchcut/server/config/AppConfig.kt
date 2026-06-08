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
) {
    companion object {
        /** Read config from [env] (defaults to the process environment). */
        fun fromEnv(env: (String) -> String? = System::getenv): AppConfig {
            val url = env("DATABASE_URL")
                ?: error("DATABASE_URL not set (expected a jdbc:postgresql://… URL)")
            return AppConfig(
                databaseUrl = url,
                databaseUser = env("DATABASE_USER"),
                databasePassword = env("DATABASE_PASSWORD"),
                port = env("PORT")?.toInt() ?: 8080,
            )
        }
    }
}
