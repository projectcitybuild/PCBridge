import me.drownek.plugwright.local.LocalMode

plugins {
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
    alias(libs.plugins.plugwright)
    id("pcbridge.e2e-permissions")
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
    gradlePluginPortal()
}

/**
 * The loader plugin JAR. It contains the engine API and the libraries that
 * each engine shares (see `sharedWithLoader` in `:app:engine`), and loads the
 * engine JAR from `plugins/PCBridge/engine`.
 */
dependencies {
    implementation(project(":app:engine-api"))
    implementation(libs.mccoroutine.api)
    implementation(libs.mccoroutine.core)

    // The Kotlin standard library finds kotlin-reflect with its own class
    // loader. Thus kotlin-reflect must be in the same JAR.
    implementation(kotlin("reflect"))
}

/**
 * The runtime libraries of the engine. The loader resolves its own libraries
 * with the same versions, because the engine uses the copies in the loader JAR.
 */
val engineRuntimeClasspath: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
        attribute(TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE, objects.named(TargetJvmEnvironment.STANDARD_JVM))
    }
}

dependencies {
    engineRuntimeClasspath(project(":app:engine"))
}

configurations.runtimeClasspath {
    shouldResolveConsistentlyWith(engineRuntimeClasspath)
}

val engineJar: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}

dependencies {
    engineJar(project(path = ":app:engine", configuration = "shadowRuntimeElements"))
}

/**
 * Copies the engine JAR to a fixed path, for the development server and the
 * end-to-end tests.
 */
val stageEngine by tasks.registering(Sync::class) {
    from(engineJar)
    into(layout.buildDirectory.dir("engine"))
    rename { "pcbridge-engine.jar" }
}
val stagedEngineJar = layout.buildDirectory.file("engine/pcbridge-engine.jar")

/**
 * Copies the engine JAR to the development server. Run `/pcbridge hotreload`
 * after this task to load it without a restart.
 */
val deployEngineToRunServer by tasks.registering(Copy::class) {
    group = "run paper"
    description = "Copies the engine JAR to the development server"
    from(stageEngine)
    into(layout.projectDirectory.dir("run/plugins/PCBridge/engine"))
}

tasks {
    build {
        dependsOn(shadowJar)
    }
    processResources {
        val pluginVersion = project.version.toString()
        inputs.property("version", pluginVersion)
        filesMatching("paper-plugin.yml") {
            expand("version" to pluginVersion)
        }
    }
    shadowJar {
        // Outputs the JAR to a location specified in the .env file if present.
        //
        // Useful for faster testing, since we can output the JAR directly to the "plugins"
        // folder if you wish to manually boot up a server yourself
        archiveBaseName.set("pcbridge")
        archiveClassifier.set("")
        destinationDirectory.set(
            File(env.fetchOrNull("BUILD_OUTPUT_DIR") ?: "build/release"),
        )
        archiveVersion.set(project.version.toString())
    }
    runServer {
        dependsOn(deployEngineToRunServer)
        minecraftVersion("1.21.10")
        systemProperty("com.mojang.eula.agree", "true")
        downloadPlugins {
            modrinth("LuckPerms", "v5.5.17-bukkit")
            modrinth("essentialsx", "2.21.2")

            // TODO: re-enable once it supports Paper 1.21.8
            // modrinth("dynmap", "3.7-beta-8")
        }
    }
}

plugwright {
    testsDir.set(file("src/test/e2e"))
    downloadNode.set(false)

    environments {
        create("local", LocalMode) {
            minecraftVersion.set("1.21.10")
            acceptEula.set(true)

            plugins {
                local("stub-pcb-api")
                local("reset-player-permissions")
            }

            downloadPlugins {
                url("https://cdn.modrinth.com/data/Vebnzrzj/versions/OrIs0S6b/LuckPerms-Bukkit-5.5.17.jar")
            }

            writeFiles {
                file("plugins/PCBridge/engine/pcbridge-engine.jar", stagedEngineJar.get().asFile)
                // The tests put players in the air above y=79. A usual world has
                // a random seed, thus there can be a hill. The top block of this
                // flat world is at y=69.
                file(
                    "server.properties",
                    """
                    online-mode=false
                    enforce-secure-profile=false
                    level-type=minecraft:flat
                    generate-structures=false
                    generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:stone","height":129},{"block":"minecraft:dirt","height":3},{"block":"minecraft:grass_block","height":1}]}
                    """.trimIndent(),
                )
                file(
                    "plugins/PCBridge/config.json",
                    """
                    {
                      "environment": "E2E",
                      "api": {
                        "token": "pcbridge_local",
                        "base_url": "http://127.0.0.1:18080/",
                        "log_level": "trace"
                      },
                      "web_server": {
                        "token": "pcbridge_e2e_local_only",
                        "host": "127.0.0.1",
                        "port": 8080
                      },
                      "observability": {
                        "sentry_dsn": "",
                        "trace_sample_rate": 1.0
                      },
                      "votifier": {
                        "enabled": false,
                        "host": "0.0.0.0",
                        "port": 8192,
                        "token": "REPLACE_WITH_A_RANDOM_SECRET"
                      },
                      "teleportation_enabled": true,
                      "discord": {
                        "content_alert_webhook": ""
                      }
                    }
                    """.trimIndent(),
                )
            }
        }
    }
}

tasks.matching { it.name.startsWith("plugwright") }.configureEach {
    dependsOn(stageEngine)
}
