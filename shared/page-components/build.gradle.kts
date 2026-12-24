plugins {
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":core:l10n"))
    implementation(project(":core:pcbridge-api"))

    testImplementation(project(":core:support:tests"))
}
