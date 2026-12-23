repositories {
    mavenCentral()
}

/**
 * Core modules must not depend on other core modules. If a core module needs
 * another one, use an interface and connect the modules in `app:engine`, or
 * put the code in `runtime`.
 *
 * Tests can use other core modules. `core:support:tests` is only for tests,
 * thus the rule does not apply to it.
 */
val testSupportPath = ":core:support:tests"
val productionConfigurations = listOf("api", "implementation", "compileOnly", "runtimeOnly")

subprojects.filter { it.path != testSupportPath }.forEach { module ->
    module.afterEvaluate {
        val coreDependencies = productionConfigurations
            .mapNotNull(configurations::findByName)
            .flatMap { it.dependencies.withType<ProjectDependency>() }
            .map { it.path }
            .filter { it.startsWith(":core:") }

        check(coreDependencies.isEmpty()) {
            "$path must not depend on other core modules: $coreDependencies"
        }
    }
}
