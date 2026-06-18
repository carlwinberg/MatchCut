import org.jetbrains.compose.resources.ResourcesExtension.ResourceClassGeneration
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            // Bundled OFL typefaces for the "Tungsten & Paper" theme (MCG-159):
            // Fraunces / Newsreader / Inter under composeResources/font/, reached
            // through the generated MatchCutRes accessor.
            implementation(compose.components.resources)

            // Shared wire contract with the server (MCG-56). api so the DTOs are
            // visible to androidApp through :shared.
            api(project(":protocol"))

            // Decided stack (skeleton wiring — MCG-22)
            implementation(libs.koin.core)
            implementation(libs.ktor.client.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.sqldelight.runtime)
            implementation(libs.okio)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.sqldelight.android.driver)
            // Framework SupportSQLite factory to open a pack file at an absolute path (MCG-46).
            implementation(libs.androidx.sqlite.framework)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.sqldelight.native.driver)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.okio.fakefilesystem)
        }
        androidUnitTest.dependencies {
            // JVM SQLDelight driver for DB tests that need to actually run queries.
            implementation(libs.sqldelight.sqlite.driver)
        }
    }
}

// Generate the typed resource accessor for the bundled fonts (MCG-159). Pinned to a
// stable package so theme code imports it directly; Always so it generates even though
// :shared is a library module.
compose.resources {
    publicResClass = true
    packageOfResClass = "com.swordstream.matchcut.ui.theme.generated"
    generateResClass = ResourceClassGeneration.Always
}

android {
    namespace = "com.swordstream.matchcut.shared"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.androidMinSdk.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

sqldelight {
    databases {
        create("MatchCutDb") {
            packageName.set("com.swordstream.matchcut.db")
        }
    }
}
