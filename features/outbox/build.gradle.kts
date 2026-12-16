plugins {
    id("pcbridge.feature-conventions")
}

// Same name and version as :core:outbox, so Gradle would substitute one for the other.
group = "${project.group}.features"

dependencies {
    implementation(project(":core:outbox"))
    implementation(project(":core:permissions"))
    implementation(project(":platform:paper"))
    implementation(project(":runtime"))
}
