/**
 * Shared modules contain code that more than one module can use. They can
 * depend on `core:*`, `platform:*` and `runtime`. They must not depend on
 * `features:*` or `integrations:*`.
 *
 * If `runtime` uses a shared module, that module cannot depend on `runtime`.
 */
repositories {
    mavenCentral()
}
