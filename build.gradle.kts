import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

val sharedGroup = "com.projectcitybuild.pcbridge"

// The release workflow sets this property. Other builds use the default value.
val sharedVersion = providers.gradleProperty("releaseVersion").getOrElse("7.0.0")

group = sharedGroup
version = sharedVersion

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)

    alias(libs.plugins.openapi.generator) apply false
    alias(libs.plugins.ktlint)
    alias(libs.plugins.dotenv)
    jacoco
}

repositories {
    mavenCentral()
}

subprojects {
    group = sharedGroup
    version = sharedVersion

    plugins.apply("org.jetbrains.kotlin.jvm")
    plugins.apply("org.jlleitschuh.gradle.ktlint")
    plugins.apply("org.jetbrains.kotlin.plugin.serialization")
    plugins.apply("jacoco")

    dependencies {
        // Kotlin
        implementation(kotlin("stdlib-jdk8"))
        implementation(rootProject.libs.kotlinx.coroutines.core)
        implementation(rootProject.libs.kotlinx.serialization.json)

        // Tests
        testImplementation(rootProject.libs.kotlinx.coroutines.test)
        testImplementation(rootProject.libs.junit.jupiter.api)
        testRuntimeOnly(rootProject.libs.junit.jupiter.engine)
        testRuntimeOnly(rootProject.libs.junit.platform.launcher)
        testImplementation(rootProject.libs.mockito.kotlin)
        testImplementation(rootProject.libs.mockito.core)
    }

    tasks.withType<KotlinCompile> {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    tasks.test {
        useJUnitPlatform()

        // https://github.com/mockito/mockito/issues/3037
        jvmArgs("-XX:+EnableDynamicAgentLoading")

        // https://docs.junit.org/current/user-guide/#extensions-registration-automatic
        jvmArgs("-Djunit.jupiter.extensions.autodetection.enabled=true")

        // Run report after tests
        finalizedBy("jacocoTestReport")
    }

    tasks.withType<JacocoReport> {
        reports {
            xml.required.set(true)
            html.required.set(true)
        }
    }

    tasks.check {
        dependsOn(tasks.jacocoTestReport)
    }
}
