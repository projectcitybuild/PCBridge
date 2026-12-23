plugins {
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":core:observability"))
    implementation(project(":core:utils"))
    implementation(project(":core:permissions"))
    implementation(project(":core:l10n"))

    implementation(libs.mccoroutine.api)
    implementation(libs.mccoroutine.core)

    testImplementation(project(":core:support:tests"))
}
