repositories {
    mavenCentral()
}

dependencies {
    api(libs.klogging)
    implementation(libs.sentry)
    implementation(libs.sentry.opentelemetry)
    implementation(libs.sentry.opentelemetry.bootstrap)
    implementation(libs.opentelemetry.kotlin)

    testImplementation(project(":core:support:tests"))
}
