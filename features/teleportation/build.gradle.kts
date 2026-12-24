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
    implementation(project(":shared:cooldowns"))
    implementation(project(":shared:page-components"))
    implementation(project(":runtime"))
    implementation(project(":shared:teleporter"))
}
