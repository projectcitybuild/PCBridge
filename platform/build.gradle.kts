repositories {
    mavenCentral()
}

/**
 * Platform modules contain code that wraps or extends the API of the platform.
 * They can depend on `core:*`, but not on `core:pcbridge-api`, because the
 * platform does not know about PCB.
 */
val productionConfigurations = listOf("api", "implementation", "compileOnly", "runtimeOnly")

subprojects.forEach { module ->
    module.afterEvaluate {
        val forbiddenDependencies = productionConfigurations
            .mapNotNull(configurations::findByName)
            .flatMap { it.dependencies.withType<ProjectDependency>() }
            .map { it.path }
            .filter { !it.startsWith(":core:") || it == ":core:pcbridge-api" }

        check(forbiddenDependencies.isEmpty()) {
            "$path must depend only on core modules that do not know about PCB: $forbiddenDependencies"
        }
    }
}
