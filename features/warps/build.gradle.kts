plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:permissions"))
    implementation(project(":platform:paper"))
    implementation(project(":platform:web-server"))
    implementation(project(":shared:page-components"))
    implementation(project(":runtime"))
    implementation(project(":shared:teleporter"))
}
