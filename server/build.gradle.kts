import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    application
}

dependencies {
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.auth)
    // MCG-78: per-handle + global rate limiting on the score API.
    implementation(libs.ktor.server.rate.limit)
    // MCG-58: JSON content negotiation for the score API (the :protocol DTOs).
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.logback.classic)
    // Shared wire contract with the client (MCG-56) — one definition of the score
    // DTOs; brings the kotlinx.serialization runtime transitively.
    implementation(project(":protocol"))
    // MCG-52: schema migrations runner.
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    implementation(libs.postgresql)
    // MCG-54: connection pool to the managed Postgres (MCG-51).
    implementation(libs.hikaricp)
    // MCG-57: read the built pack SQLite (the re-scorer's answer key).
    implementation(libs.sqlite.jdbc)
    // When the first cross-tier wire DTO lands (MCG-11), this depends on a small
    // multiplatform :protocol module shared with the client — see
    // docs/adr/0001-backend-repo-location.md. The MCG-54 score routes are stubs
    // that don't consume the DTO yet, so the module is still deferred to MCG-11.

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.content.negotiation)
}

application {
    mainClass.set("com.swordstream.matchcut.server.ApplicationKt")
}

// MCG-52: run Flyway migrations against DATABASE_URL (a jdbc:postgresql://… URL),
// in CI and locally. Credentials via DATABASE_USER / DATABASE_PASSWORD env (or the
// URL). Standalone from the service so the deploy pipeline (MCG-55) can run it as a
// discrete step before the container rolls.
tasks.register<JavaExec>("migrate") {
    group = "application"
    description = "Apply Flyway migrations to the DATABASE_URL Postgres."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.swordstream.matchcut.server.db.MigrationsKt")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
