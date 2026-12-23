plugins {
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
    maven {
        name = "essentialsx-releases"
        url = uri("https://repo.essentialsx.net/releases/")
    }
}

dependencies {
    implementation(project(":core:local-config"))
    implementation(project(":core:date-time"))
    implementation(project(":core:observability"))
    implementation(project(":platform:paper"))
    implementation(project(":runtime"))
    implementation(libs.mccoroutine.api)
    implementation(libs.koin.core)

    compileOnly(libs.essentialsx)
}
