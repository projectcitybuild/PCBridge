plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:date-time"))
    implementation(project(":platform:paper"))
    implementation(project(":runtime"))
}
