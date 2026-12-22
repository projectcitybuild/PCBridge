repositories {
    mavenCentral()
}

dependencies {
    api(project(":core:observability"))
    api(project(":core:pcbridge-api"))
    api("org.junit.jupiter:junit-jupiter-api:5.8.2")
}
