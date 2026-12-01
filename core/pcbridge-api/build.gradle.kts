import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import org.jlleitschuh.gradle.ktlint.tasks.KtLintCheckTask
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask
import java.net.HttpURLConnection
import java.net.URI

plugins {
    id("org.openapi.generator")
}

repositories {
    mavenCentral()
}

val pcbApiBaseUrl = providers.gradleProperty("pcbApiBaseUrl")
    .orElse(providers.environmentVariable("PCB_API_BASE_URL"))
    .orElse("https://api.projectcitybuild.com")
    .map { it.trimEnd('/') }

val pcbApiOpenApiUrl = pcbApiBaseUrl.map { "$it/docs/api.json" }
val downloadedOpenApiSpec = layout.buildDirectory.file("openapi/v3.json")
val generatedOpenApiModels = layout.buildDirectory.dir("generated/openapi/src/main/kotlin")
val openApiSourceSet = sourceSets.create("openApi") {
    kotlin.srcDir(generatedOpenApiModels)
}

configurations["openApiImplementation"].extendsFrom(configurations["implementation"])
configurations["openApiCompileOnly"].extendsFrom(configurations["compileOnly"])

sourceSets.main {
    compileClasspath += openApiSourceSet.output
    runtimeClasspath += openApiSourceSet.output
}

sourceSets.test {
    compileClasspath += openApiSourceSet.output
    runtimeClasspath += openApiSourceSet.output
}

val downloadPcbOpenApi = tasks.register("downloadPcbOpenApi") {
    inputs.property("openApiUrl", pcbApiOpenApiUrl)
    outputs.file(downloadedOpenApiSpec)
    outputs.upToDateWhen { false }

    doLast {
        val connection = URI(pcbApiOpenApiUrl.get()).toURL().openConnection() as? HttpURLConnection
            ?: error("The PCB OpenAPI URL must use HTTP or HTTPS.")

        connection.connectTimeout = 10_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true

        try {
            val statusCode = connection.responseCode
            check(statusCode in 200..299) {
                "Failed to download the PCB OpenAPI document from ${pcbApiOpenApiUrl.get()}: HTTP $statusCode."
            }

            val outputFile = downloadedOpenApiSpec.get().asFile
            outputFile.parentFile.mkdirs()
            connection.inputStream.use { input ->
                outputFile.outputStream().use(input::copyTo)
            }
        } finally {
            connection.disconnect()
        }
    }
}

openApiGenerate {
    generatorName.set("kotlin")
    inputSpec.set(downloadedOpenApiSpec.get().asFile.path)
    outputDir.set(layout.buildDirectory.dir("generated/openapi").get().asFile.path)
    modelPackage.set("com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi")
    configOptions.set(
        mapOf(
            "serializationLibrary" to "gson",
            "dateLibrary" to "string",
        ),
    )
    globalProperties.set(
        mapOf(
            "models" to "",
            "apis" to "false",
            "supportingFiles" to "false",
            "modelDocs" to "false",
            "modelTests" to "false",
        ),
    )
}

tasks.named<GenerateTask>("openApiGenerate") {
    dependsOn(downloadPcbOpenApi)
}

tasks.named<KotlinCompile>("compileOpenApiKotlin") {
    dependsOn(tasks.named<GenerateTask>("openApiGenerate"))
}

tasks.named<KotlinCompile>("compileKotlin") {
    dependsOn(tasks.named<KotlinCompile>("compileOpenApiKotlin"))
}

tasks.named<KtLintCheckTask>("runKtlintCheckOverMainSourceSet") {
    setSource(sourceSets["main"].allSource)
}

tasks.named<Jar>("jar") {
    from(openApiSourceSet.output)
}

tasks.matching {
    it.name == "runKtlintCheckOverOpenApiSourceSet" || it.name == "ktlintOpenApiSourceSetCheck"
}.configureEach {
    enabled = false
}

dependencies {
    api(project(":core:http"))

    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
