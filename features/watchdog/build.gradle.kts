plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:local-config"))
    implementation(project(":core:outbox"))
    implementation(project(":platform:paper"))
    implementation(project(":runtime"))
}
