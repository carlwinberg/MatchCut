import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// :protocol (MCG-56) — the shared wire contract between the KMP client (:shared)
// and the JVM server (:server), per ADR-0001. kotlinx.serialization DTOs ONLY:
// no Compose / Android UI / SQLDelight / Ktor deps. Targets mirror :shared
// (android + ios) and add jvm() so the plain-JVM :server can consume it.

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    jvm()
    iosX64()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            // api: consumers (incl. :server) get the serialization runtime transitively.
            api(libs.kotlinx.serialization.json)
            // Multiplatform base64url + sha256 for the device-assertion token (MCG-62).
            implementation(libs.okio)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

android {
    namespace = "com.swordstream.matchcut.protocol"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.androidMinSdk.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
