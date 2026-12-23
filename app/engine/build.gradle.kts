/**
 * The engine JAR: all PCBridge features and services.
 *
 * The loader plugin (`:app:paper-plugin`) loads this JAR in its own class
 * loader, and can replace it while the server runs. The loader JAR supplies the
 * libraries in [sharedWithLoader], thus this JAR does not contain them.
 */
plugins {
    id("com.github.johnrengelman.shadow") version "8.1.1"
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
    gradlePluginPortal()

    maven {
        name = "dynmap"
        url = uri("https://repo.mikeprimm.com/")
    }
    maven {
        name = "essentialsx-releases"
        url = uri("https://repo.essentialsx.net/releases/")
    }
}

/**
 * Libraries that the loader JAR contains. The engine class loader asks the
 * loader class loader first, thus copies in this JAR would not be used.
 *
 * Keep this list the same as the libraries in the loader JAR.
 */
val sharedWithLoader = listOf(
    "org.jetbrains.kotlin:kotlin-stdlib.*",
    "org.jetbrains.kotlin:kotlin-reflect",
    "org.jetbrains.kotlinx:kotlinx-coroutines-core.*",
    "org.jetbrains.kotlinx:kotlinx-serialization-core.*",
    "org.jetbrains.kotlinx:kotlinx-serialization-json.*",
    "com.github.shynixn.mccoroutine:mccoroutine-bukkit-api",
    "com.github.shynixn.mccoroutine:mccoroutine-bukkit-core",
    "org.jetbrains:annotations",
)

dependencies {
    compileOnly(project(":app:engine-api"))
    testImplementation(project(":app:engine-api"))

    implementation(project(":core:http"))
    implementation(project(":core:pcbridge-api"))
    implementation(project(":platform:web-server"))

    // Core
    implementation(project(":core:observability"))
    implementation(project(":core:utils"))
    implementation(project(":core:file-storage"))
    implementation(project(":core:local-config"))
    implementation(project(":core:discord"))
    implementation(project(":core:date-time"))
    implementation(project(":core:pagination"))
    implementation(project(":core:support:component"))
    implementation(project(":core:support:java"))
    implementation(project(":core:l10n"))
    implementation(project(":core:permissions"))
    implementation(project(":core:outbox"))
    implementation(project(":core:persistence-sqlite"))
    implementation(project(":persistence:sqlite"))

    // Platform
    implementation(project(":platform:paper"))

    // Runtime
    implementation(project(":runtime"))

    testImplementation(project(":core:support:tests"))

    // Integrations
    implementation(project(":integrations:dynmap"))
    implementation(project(":integrations:luckperms"))
    implementation(project(":integrations:essentials"))

    // Features
    implementation(project(":features:announcements"))
    implementation(project(":features:bans"))
    implementation(project(":features:building"))
    implementation(project(":features:builds"))
    implementation(project(":features:chat-badge"))
    implementation(project(":features:audit"))
    implementation(project(":features:chat-formatting"))
    implementation(project(":features:config"))
    implementation(project(":features:discord-bridge"))
    implementation(project(":features:gameplay"))
    implementation(project(":features:homes"))
    implementation(project(":features:mail"))
    implementation(project(":features:maintenance"))
    implementation(project(":features:moderate"))
    implementation(project(":features:onboarding"))
    implementation(project(":features:outbox"))
    implementation(project(":features:pim"))
    implementation(project(":features:register"))
    implementation(project(":features:roles"))
    implementation(project(":features:server-links"))
    implementation(project(":features:spawns"))
    implementation(project(":features:staff-chat"))
    implementation(project(":features:stats"))
    implementation(project(":features:sync"))
    implementation(project(":features:teleportation"))
    implementation(project(":features:votes"))
    implementation(project(":features:warnings"))
    implementation(project(":features:warps"))
    implementation(project(":features:worlds"))
    implementation(project(":features:watchdog"))
    implementation(project(":features:workstations"))

    // Libraries
    compileOnly("com.github.shynixn.mccoroutine:mccoroutine-bukkit-api:2.15.0")
    implementation("io.sentry:sentry:8.27.1")
    implementation("io.sentry:sentry-opentelemetry-agentless:8.27.1")
    implementation("io.opentelemetry:opentelemetry-extension-kotlin:1.43.0")
    implementation("io.klogging:klogging:0.11.6")
    implementation("io.insert-koin:koin-core:3.5.6")
    implementation("io.github.reactivecircus.cache4k:cache4k:0.13.0")
    implementation("io.github.petertrr:kotlin-multiplatform-diff:0.7.0")
}

tasks {
    build {
        dependsOn(shadowJar)
    }
    shadowJar {
        // Outputs the JAR to the "engine" folder of the plugin data folder, if
        // BUILD_OUTPUT_DIR in the .env file points to a "plugins" folder.
        archiveBaseName.set("pcbridge-engine")
        archiveClassifier.set("")
        archiveVersion.set(project.version.toString())
        destinationDirectory.set(
            env.fetchOrNull("BUILD_OUTPUT_DIR")
                ?.let { File(it, "PCBridge/engine") }
                ?: layout.buildDirectory.dir("release").get().asFile,
        )
        manifest {
            attributes("Implementation-Version" to project.version.toString())
        }
        dependencies {
            exclude(project(":app:engine-api"))
            sharedWithLoader.forEach { exclude(dependency(it)) }
        }
    }
}
