rootProject.name = "MatchCut"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

include(":protocol")
include(":shared")
include(":androidApp")
include(":server")
