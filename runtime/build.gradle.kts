plugins {
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
}

/**
 * Put code in `runtime` only if it is one of these:
 *
 * - A hook that features implement or register.
 * - A part of the player session lifecycle.
 * - A service that many features use, and that is a part of these two.
 *
 * If code has one user, put it in the module of that user. If more than one
 * module uses it, and it is not a part of the list above, put it in `shared:*`.
 */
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
