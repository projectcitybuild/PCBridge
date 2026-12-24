plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:date-time"))
    implementation(project(":core:local-config"))
    implementation(project(":platform:paper"))
    implementation(project(":shared:scheduling"))
    implementation(project(":runtime"))
}
