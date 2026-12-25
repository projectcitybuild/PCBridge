import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import org.jlleitschuh.gradle.ktlint.tasks.KtLintCheckTask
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
val openApiSpec = layout.projectDirectory.file("src/main/openapi/v3.json")
val openApiCorrections = layout.projectDirectory.file("src/main/openapi/corrections.json")
val correctedOpenApiSpec = layout.buildDirectory.file("openapi/v3.json")
val generatedOpenApiSources = layout.buildDirectory.dir("generated/openapi/src/main/kotlin")
val openApiSourceSet = sourceSets.create("openApi") {
    kotlin.srcDir(generatedOpenApiSources)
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

tasks.register("downloadPcbOpenApi") {
    inputs.property("openApiUrl", pcbApiOpenApiUrl)
    outputs.file(openApiSpec)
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

            val outputFile = openApiSpec.asFile
            outputFile.parentFile.mkdirs()
            connection.inputStream.use { input ->
                outputFile.outputStream().use(input::copyTo)
            }
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * Applies a JSON Merge Patch (RFC 7396): objects merge, null removes a key, and
 * all other values replace the target.
 */
fun mergePatch(
    target: Any?,
    patch: Any?,
): Any? {
    if (patch !is Map<*, *>) return patch
    val merged = LinkedHashMap<Any?, Any?>((target as? Map<*, *>).orEmpty())
    patch.forEach { (key, value) ->
        if (value == null) merged.remove(key) else merged[key] = mergePatch(merged[key], value)
    }
    return merged
}

val correctPcbOpenApi = tasks.register("correctPcbOpenApi") {
    description = "Applies corrections.json to the PCB OpenAPI snapshot."
    inputs.files(openApiSpec, openApiCorrections)
    outputs.file(correctedOpenApiSpec)

    doLast {
        val corrected = mergePatch(
            target = JsonSlurper().parse(openApiSpec.asFile),
            patch = JsonSlurper().parse(openApiCorrections.asFile),
        )
        correctedOpenApiSpec.get().asFile.writeText(JsonOutput.toJson(corrected))
    }
}

openApiGenerate {
    generatorName.set("kotlin")
    library.set("jvm-retrofit2")
    inputSpec.set(correctedOpenApiSpec.get().asFile.path)
    outputDir.set(layout.buildDirectory.dir("generated/openapi").get().asFile.path)
    // Without this, models that the specification no longer has stay in the build.
    cleanupOutput.set(true)
    // Names each inline schema after its own operation. If schemas are reused, a new
    // endpoint in the specification can change the name of an existing model.
    inlineSchemaOptions.set(mapOf("SKIP_SCHEMA_REUSE" to "true"))
    typeMappings.set(mapOf("decimal" to "kotlin.Double", "number" to "kotlin.Double"))
    packageName.set("com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.openapi")
    apiPackage.set("com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.openapi")
    modelPackage.set("com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi")
    configOptions.set(
        mapOf(
            "serializationLibrary" to "gson",
            "dateLibrary" to "string",
            "useCoroutines" to "true",
            // Retrofit throws an exception for an error response only if the return type is the body
            "useResponseAsReturnType" to "false",
        ),
    )
    globalProperties.set(
        mapOf(
            "models" to "",
            // The tags of the endpoints to generate. PCBRequest has all other endpoints.
            "apis" to "MinecraftCosmetic,MinecraftPlayerLoadout,MinecraftPlayerTeleport,MinecraftPlayerTeleportIngest",
            "apiDocs" to "false",
            "apiTests" to "false",
            // Each generated API imports this file
            "supportingFiles" to "CollectionFormats.kt",
            "modelDocs" to "false",
            "modelTests" to "false",
        ),
    )
}

tasks.named<org.openapitools.generator.gradle.plugin.tasks.ValidateTask>("openApiValidate") {
    dependsOn(correctPcbOpenApi)
    inputSpec.set(correctedOpenApiSpec.get().asFile.path)
}

tasks.named("openApiGenerate") {
    dependsOn(correctPcbOpenApi)
}

tasks.named<KotlinCompile>("compileOpenApiKotlin") {
    dependsOn(tasks.named("openApiGenerate"))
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
    api(libs.retrofit)
    api(libs.retrofit.gson)
    api(libs.okhttp.logging.interceptor)
    api(libs.opentelemetry.okhttp)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.opentelemetry.sdk.trace)
}
