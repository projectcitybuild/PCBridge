plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:utils"))
    implementation(project(":platform:paper"))
    implementation(project(":runtime"))
}
