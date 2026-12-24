/**
 * Shared modules contain code that more than one module can use. They can
 * depend on `core:*`, `platform:*` and `runtime`. They must not depend on
 * `features:*` or `integrations:*`.
 *
 * If `runtime` uses a shared module, that module cannot depend on `runtime`.
 *
 * The name of a shared module must be different from the names of all other
 * modules. Gradle identifies a module by its group and name, not by its path.
 * If two names are the same, Gradle can remove the classes of one module from
 * the engine JAR, and the build does not fail.
 */
repositories {
    mavenCentral()
}

val productionConfigurations = listOf("api", "implementation", "compileOnly", "runtimeOnly")

subprojects.forEach { module ->
    val sameName = rootProject.allprojects.filter { it.name == module.name && it.path != module.path }
    check(sameName.isEmpty()) {
        "${module.path} must not have the same name as ${sameName.map { it.path }}"
    }

    module.afterEvaluate {
        val forbiddenDependencies = productionConfigurations
            .mapNotNull(configurations::findByName)
            .flatMap { it.dependencies.withType<ProjectDependency>() }
            .map { it.path }
            .filter { it.startsWith(":features:") || it.startsWith(":integrations:") }

        check(forbiddenDependencies.isEmpty()) {
            "$path must not depend on features or integrations: $forbiddenDependencies"
        }
    }
}
