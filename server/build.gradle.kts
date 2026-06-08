import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    application
}

dependencies {
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.logback.classic)
    // When the first cross-tier wire DTO lands (MCG-11), this depends on a small
    // multiplatform :protocol module shared with the client — see
    // docs/adr/0001-backend-repo-location.md.
}

application {
    mainClass.set("com.swordstream.matchcut.server.ApplicationKt")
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
