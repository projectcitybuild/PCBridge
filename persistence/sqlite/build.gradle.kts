plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:outbox"))
    implementation(project(":core:persistence-sqlite"))
    implementation(project(":features:bans"))

    testImplementation(project(":core:support:tests"))
}
