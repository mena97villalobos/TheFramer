pluginManagement {
    repositories {
        maven("https://maven.pkg.github.com/mena97villalobos/gradle-platform") {
            credentials {
                username = providers.gradleProperty("gpr.user").orElse(providers.environmentVariable("GPR_USER")).orNull
                password = providers.gradleProperty("gpr.key").orElse(providers.environmentVariable("GPR_TOKEN")).orNull
            }
            content { includeGroup("com.mena97villalobos.platform") }
        }
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

plugins {
    id("com.mena97villalobos.platform") version "2026.12.8"
}

rootProject.name = "TheFramer"
include(":shared", ":androidApp")
