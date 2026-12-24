/**
 * Shared modules contain code that more than one module can use. They can
 * depend on `core:*` and `platform:*` modules. They must not depend on
 * `runtime`, `features:*` or `integrations:*`.
 */
repositories {
    mavenCentral()
}
