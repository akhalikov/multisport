import dev.monosoul.jooq.RecommendedVersions

plugins {
    kotlin("jvm")
    // Kotlin classes are FINAL by default (in Java you'd have to write `final class`).
    // CDI/Quarkus needs to subclass beans to proxy them, so this compiler plugin
    // "opens" classes carrying the annotations listed in the allOpen block below.
    kotlin("plugin.allopen")
    id("io.quarkus")
    // jOOQ code generation: Flyway migrates a throwaway Postgres → typed query classes,
    // so the compiler catches every query a schema change broke.
    id("dev.monosoul.jooq-docker")
}

repositories {
    mavenCentral()
}

val quarkusPlatformGroupId: String by project
val quarkusPlatformArtifactId: String by project
val quarkusPlatformVersion: String by project

dependencies {
    // BOM: pins versions of all Quarkus extensions (like a Maven parent POM)
    implementation(enforcedPlatform("$quarkusPlatformGroupId:$quarkusPlatformArtifactId:$quarkusPlatformVersion"))

    implementation("io.quarkus:quarkus-kotlin")
    implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8")

    // REST with Jackson JSON (JAX-RS annotations — familiar from Java EE / MicroProfile)
    implementation("io.quarkus:quarkus-rest-jackson")
    // without it Jackson ignores Kotlin defaults, so a session sent without steps is refused
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")

    // Postgres + Flyway migrations
    implementation("io.quarkus:quarkus-jdbc-postgresql")
    implementation("io.quarkus:quarkus-flyway")

    // the daily Garmin sync (ADR 0019)
    implementation("io.quarkus:quarkus-scheduler")

    // /q/health endpoints (readiness includes a DB connection check)
    implementation("io.quarkus:quarkus-smallrye-health")

    // jOOQ runtime: the codegen plugin's version, so generated code and runtime always match
    implementation("org.jooq:jooq:${RecommendedVersions.JOOQ_VERSION}")
    // JDBC driver and Flyway for the code generator itself
    jooqCodegen("org.postgresql:postgresql:42.7.4")
    jooqCodegen("org.flywaydb:flyway-database-postgresql:${RecommendedVersions.FLYWAY_VERSION}")

    testImplementation("io.quarkus:quarkus-junit5")
    testImplementation("io.rest-assured:rest-assured")
    // kotlin.test assertions on JUnit 5 (engine unit tests, no Quarkus needed)
    testImplementation(kotlin("test"))
    // mocks for the use case unit tests (version managed by the Quarkus BOM)
    testImplementation("org.mockito:mockito-core")
}

// --- jOOQ code generation (ADR 0012) -------------------------------------------
// generateJooqClasses runs the Flyway migrations on a throwaway Postgres 16 (Testcontainers, needs
// Docker) and generates the classes into build/. compileKotlin depends on it; it reruns when a
// migration changes. The Railway build has no Docker, so build.sh sets JOOQ_DB_HOST to its own Postgres.
jooq {
    val externalDbHost = System.getenv("JOOQ_DB_HOST")
    if (externalDbHost == null) {
        withContainer {
            image { name = "postgres:16-alpine" }
        }
    } else {
        withoutContainer {
            db {
                host = externalDbHost
                port = 5432
                name = "multisport"
                username = "postgres"
                password = "postgres"
            }
        }
    }
}

tasks.generateJooqClasses {
    schemas.set(listOf("public"))
    // No schema segment in the package: multisport.jooq.tables.*, as before.
    outputSchemaToDefault.set(setOf("public"))
    basePackageName.set("multisport.jooq")
    outputDirectory.set(layout.buildDirectory.dir("generated-sources/jooq"))
    // KotlinGenerator: generated records are Kotlin, with nullability taken from the schema.
    usingJavaConfig {
        withName("org.jooq.codegen.KotlinGenerator")
    }
}

sourceSets["main"].kotlin.srcDir(tasks.generateJooqClasses)

group = "multisport"
version = "0.1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

allOpen {
    annotation("jakarta.ws.rs.Path")
    annotation("jakarta.enterprise.context.ApplicationScoped")
    annotation("jakarta.persistence.Entity")
    annotation("io.quarkus.test.junit.QuarkusTest")
}

kotlin {
    compilerOptions {
        // emit method parameter names into bytecode — Jakarta REST relies on this
        javaParameters.set(true)
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
    systemProperty("java.util.logging.manager", "org.jboss.logmanager.LogManager")
}
