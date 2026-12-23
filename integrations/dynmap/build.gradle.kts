plugins {
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
    maven {
        name = "dynmap"
        url = uri("https://repo.mikeprimm.com/")
    }
}

dependencies {
    implementation(project(":core:observability"))
    implementation(project(":features:spawns"))
    implementation(project(":features:warps"))
    implementation(project(":features:worlds"))
    implementation(project(":platform:paper"))
    implementation(project(":runtime"))
    implementation(libs.mccoroutine.api)
    implementation(libs.koin.core)

    compileOnly(libs.dynmap.api)

    testImplementation(project(":core:support:tests"))
    testImplementation(libs.dynmap.api)
}
