plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:permissions"))
    implementation(project(":core:file-storage"))
    implementation(project(":platform:paper"))
    implementation(project(":runtime"))
    implementation(project(":shared:teleporter"))
}
