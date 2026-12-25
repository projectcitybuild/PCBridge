plugins {
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(libs.kotlin.compiler.embeddable)
}

val stringsEnSources = layout.projectDirectory
    .dir("src/main/kotlin/com/projectcitybuild/pcbridge/core/l10n")
    .asFile

tasks.named<Test>("test") {
    systemProperty("stringsEnSources", stringsEnSources.absolutePath)
    // The test reads these files. Without this input, the build cache can give an old result.
    inputs.dir(stringsEnSources)
}

val testSourceSet = sourceSets.named("test")
val auditReport = layout.buildDirectory.file("reports/l10n-audit/StringsEn-audit.txt")

tasks.register<JavaExec>("auditL10n") {
    description = "Audits localization placeholders and MiniMessage usage."
    group = "verification"
    dependsOn(tasks.named("testClasses"))
    classpath = testSourceSet.get().runtimeClasspath
    mainClass.set("com.projectcitybuild.pcbridge.core.l10n.StringsEnAuditCli")
    args(stringsEnSources.absolutePath, auditReport.get().asFile.absolutePath)
    inputs.dir(stringsEnSources)
    outputs.file(auditReport)
}
