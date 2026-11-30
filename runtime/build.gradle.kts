plugins {
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":core:http"))
    implementation(project(":core:local-config"))
    api(project(":core:pcbridge-api"))
    implementation(project(":core:observability"))
    implementation(project(":core:date-time"))
    implementation(project(":core:file-storage"))
    implementation(project(":core:l10n"))
    implementation(project(":core:utils"))
    implementation(project(":core:permissions"))
    implementation(project(":core:support:java"))
    implementation(project(":core:support:component"))
    implementation(project(":platform:paper"))
    implementation(project(":platform:web-server"))

    testImplementation(project(":core:support:tests"))

    implementation("io.opentelemetry:opentelemetry-extension-kotlin:1.43.0")
    implementation("com.github.shynixn.mccoroutine:mccoroutine-bukkit-api:2.15.0")
    implementation("com.github.shynixn.mccoroutine:mccoroutine-bukkit-core:2.15.0")
    implementation("io.insert-koin:koin-core:3.5.6")
    implementation("net.dv8tion:JDA:6.7.0") {
        exclude(module = "opus-java")
    }

    // Paper provides Log4j at runtime; do not package a second logging implementation.
    compileOnly("org.apache.logging.log4j:log4j-core:2.24.1")
}
