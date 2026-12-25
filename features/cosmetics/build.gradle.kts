plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:file-storage"))
    implementation(project(":core:outbox"))
    implementation(project(":core:permissions"))
    implementation(project(":core:utils"))
    implementation(project(":platform:paper"))
    implementation(project(":platform:web-server"))
    implementation(project(":runtime"))
    implementation(project(":shared:teleporter"))
}
