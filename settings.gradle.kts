rootProject.name = "SharedStorage"

pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://maven.kikugie.dev/snapshots")
        maven("https://maven.fabricmc.net/")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
    id("dev.kikugie.stonecutter") version "0.10-alpha.12"
}

// To support another Minecraft version, add it here and create gradle/<version with _>.versions.toml.
val versions = listOf("26.3", "26.2")

stonecutter {
    create(rootProject) {
        versions.forEach { version(it) }
        vcsVersion = versions.first()
    }
}

dependencyResolutionManagement {
    versionCatalogs {
        versions.forEach {
            create("libs" + it.replace(".", "")) {
                from(files("gradle/${it.replace(".", "_")}.versions.toml"))
            }
        }
    }
}
