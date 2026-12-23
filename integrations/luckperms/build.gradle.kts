plugins {
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":core:observability"))
    implementation(project(":runtime"))
    implementation(libs.koin.core)
    compileOnly(libs.luckperms.api)
}
