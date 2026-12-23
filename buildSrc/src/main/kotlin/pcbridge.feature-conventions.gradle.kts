/**
 * Shared conventions for `features:*` subprojects: common repositories, the
 * baseline runtime libraries every feature needs.
 *
 * Applied via `plugins { id("pcbridge.feature-conventions") }` in each
 * feature's build.gradle.kts. Project-specific dependencies (which
 * `core:*`/`platform:*`/`runtime:*`/`integrations:*`/`features:*` modules a
 * given feature needs) are declared explicitly in that feature's own
 * `dependencies {}` block, not here.
 */
plugins {
    id("pcbridge.paper-conventions")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

repositories {
    mavenCentral()
}

dependencies {
    add("implementation", project(":core:l10n"))
    add("implementation", project(":core:observability"))
    add("implementation", project(":core:pcbridge-api"))
    add("implementation", project(":core:support:component"))
    add("implementation", project(":core:support:java"))
    add("implementation", libs.findLibrary("mccoroutine-api").get())
    add("implementation", libs.findLibrary("koin-core").get())
    add("implementation", libs.findLibrary("cache4k").get())
    add("implementation", libs.findLibrary("diff").get())

    add("testImplementation", project(":core:support:tests"))
}
