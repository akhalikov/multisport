pluginManagement {
    val quarkusPluginVersion: String by settings
    val kotlinVersion: String by settings
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
    val jooqDockerPluginVersion: String by settings
    plugins {
        id("io.quarkus") version quarkusPluginVersion
        kotlin("jvm") version kotlinVersion
        kotlin("plugin.allopen") version kotlinVersion
        id("dev.monosoul.jooq-docker") version jooqDockerPluginVersion
    }
}

rootProject.name = "multisport-backend"
