/**
 * Shared Paper API repository and dependencies for projects that compile
 * against Paper.
 */
val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
val paperApiDependency = libs.findLibrary("paper-api").get()

repositories {
    maven {
        name = "papermc"
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
}

dependencies {
    add("compileOnly", paperApiDependency)
    add("testImplementation", paperApiDependency)
}
