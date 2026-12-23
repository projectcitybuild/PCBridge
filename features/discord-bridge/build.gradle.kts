plugins {
    id("pcbridge.feature-conventions")
}

dependencies {
    implementation(project(":core:local-config"))
    implementation(project(":runtime"))

    implementation("net.dv8tion:JDA:6.7.0") {
        exclude(module = "opus-java")
    }

    // Paper provides Log4j at runtime; do not package a second logging implementation.
    compileOnly("org.apache.logging.log4j:log4j-core:2.24.1")
}
