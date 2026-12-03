plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:date-time"))
    implementation(project(":core:discord"))
    implementation(project(":core:file-storage"))
    implementation(project(":core:observability"))
    implementation(project(":core:outbox"))
    implementation(project(":core:pcbridge-api"))
    implementation(project(":features:building"))
    implementation(project(":platform:paper"))
    implementation(project(":runtime"))

    testImplementation(project(":core:support:tests"))
}
