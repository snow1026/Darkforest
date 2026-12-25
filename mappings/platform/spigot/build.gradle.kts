dependencies {
    val spigot = "org.spigotmc:spigot-api:${providers.gradleProperty("spigotApiVersion").get()}"
    val snowlib = "io.github.snow1026:snowlib-api:${providers.gradleProperty("snowlibVersion").get()}"
    compileOnly(project(":darkforest-core"))
    compileOnly(spigot)
    compileOnly(snowlib)
    testImplementation(project(":darkforest-core"))
    testImplementation(spigot)
    testImplementation(snowlib)
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
