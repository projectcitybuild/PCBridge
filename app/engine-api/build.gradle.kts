/**
 * The contract between the PCBridge loader plugin and an engine JAR.
 *
 * The loader JAR contains this module, and the engine JAR does not. Thus both
 * use the same classes at runtime. A change to this module needs a full server
 * restart: increment EngineApi.VERSION when a change is not compatible.
 */
plugins {
    id("pcbridge.paper-conventions")
}

repositories {
    mavenCentral()
}
