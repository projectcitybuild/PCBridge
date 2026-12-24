plugins {
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":shared:cooldowns"))
    implementation(project(":core:local-config"))
    api(project(":core:pcbridge-api"))
    implementation(project(":core:observability"))
    implementation(project(":core:date-time"))
    implementation(project(":core:file-storage"))
    implementation(project(":core:l10n"))
    implementation(project(":core:utils"))
    implementation(project(":core:permissions"))
    implementation(project(":core:support:java"))
    implementation(project(":core:support:component"))
    implementation(project(":platform:paper"))
    implementation(project(":platform:web-server"))

    testImplementation(project(":core:support:tests"))

    implementation(libs.opentelemetry.kotlin)
    implementation(libs.mccoroutine.api)
    implementation(libs.mccoroutine.core)
    implementation(libs.koin.core)
}
