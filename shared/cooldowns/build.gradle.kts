plugins {
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":core:observability"))
    implementation(project(":core:utils"))
    implementation(project(":platform:paper"))

    testImplementation(project(":core:support:tests"))
}
