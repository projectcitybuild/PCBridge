repositories {
    mavenCentral()
}

dependencies {
    api(project(":core:observability"))
    api(project(":core:pcbridge-api"))
    api(libs.junit.jupiter.api)
}
