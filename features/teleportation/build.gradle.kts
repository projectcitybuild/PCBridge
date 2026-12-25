plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:local-config"))
    implementation(project(":core:outbox"))
    implementation(project(":core:permissions"))
    implementation(project(":core:utils"))
    implementation(project(":core:validation"))
    implementation(project(":platform:paper"))
    implementation(project(":runtime"))

    testImplementation(project(":core:file-storage"))
}
