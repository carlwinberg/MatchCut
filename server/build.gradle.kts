import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    application
}

dependencies {
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.logback.classic)
    // MCG-52: schema migrations runner.
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    implementation(libs.postgresql)
    // When the first cross-tier wire DTO lands (MCG-11), this depends on a small
    // multiplatform :protocol module shared with the client — see
    // docs/adr/0001-backend-repo-location.md.

    testImplementation(libs.kotlin.test.junit)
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
