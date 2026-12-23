repositories {
    mavenCentral()
}

dependencies {
    api(libs.klogging)
    implementation(libs.sentry)
    implementation(libs.sentry.opentelemetry)
    implementation(libs.opentelemetry.kotlin)

    testImplementation(project(":core:support:tests"))
}
