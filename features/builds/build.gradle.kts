plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:permissions"))
    implementation(project(":core:utils"))
    implementation(project(":platform:paper"))
    implementation(project(":shared:page-components"))
    implementation(project(":runtime"))
    implementation(project(":shared:teleporter"))
}
