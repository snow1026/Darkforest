dependencies {
    compileOnly(project(":darkforest-core"))
    compileOnly(project(":mappings:platform:paper"))
    compileOnly("dev.folia:folia-api:${providers.gradleProperty("foliaApiVersion").get()}")
}
