// Feature modules are isolated by capability and assembled by app:engine.
repositories {
    mavenCentral()
}

/**
 * Feature modules must not depend on other feature modules. If two features
 * must communicate, put the interface or the event in `runtime` or
 * `platform:paper`.
 */
val dependencyConfigurations = listOf(
    "api",
    "implementation",
    "compileOnly",
    "runtimeOnly",
    "testImplementation",
)

subprojects.forEach { module ->
    module.afterEvaluate {
        val featureDependencies = dependencyConfigurations
            .mapNotNull(configurations::findByName)
            .flatMap { it.dependencies.withType<ProjectDependency>() }
            .map { it.path }
            .filter { it.startsWith(":features:") }

        check(featureDependencies.isEmpty()) {
            "$path must not depend on other features: $featureDependencies"
        }
    }
}
