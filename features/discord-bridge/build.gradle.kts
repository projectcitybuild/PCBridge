plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:local-config"))
    implementation(project(":platform:paper"))
    implementation(project(":runtime"))

    implementation(libs.jda) {
        exclude(module = "opus-java")
    }

    // Paper provides Log4j at runtime; do not package a second logging implementation.
    compileOnly(libs.log4j.core)
}
