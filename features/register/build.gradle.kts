plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":features:sync"))
    implementation(project(":platform:paper"))
    implementation(project(":runtime"))
}
