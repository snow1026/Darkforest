dependencies {
    val spigotApi = "org.spigotmc:spigot-api:${providers.gradleProperty("spigotApiVersion").get()}"
    val snowlibApi = "io.github.snow1026:snowlib-api:${providers.gradleProperty("snowlibVersion").get()}"
    api(project(":darkforest-api"))
    compileOnly(spigotApi) // 플랫폼 공통 코드에서 Paper 전용 API를 쓰면 컴파일 단계에서 드러남
    compileOnly(snowlibApi) { isTransitive = false } // 서버의 SnowLibrary 플러그인이 제공함
    compileOnly("net.dv8tion:JDA:6.7.0")

    testImplementation(spigotApi)
    testImplementation(snowlibApi)
    testImplementation("net.dv8tion:JDA:6.7.0")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Spigot에만 있는 API(예: getKeyOrThrow)를 쓰면 Paper 서버에서 실행 중에야 오류가 나므로, 같은 소스를 Paper API로도 컴파일해 봄
val paperCheck: Configuration by configurations.creating { isCanBeConsumed = false }
dependencies {
    paperCheck(project(":darkforest-api"))
    paperCheck("io.papermc.paper:paper-api:${providers.gradleProperty("paperApiVersion").get()}")
    paperCheck("io.github.snow1026:snowlib-api:${providers.gradleProperty("snowlibVersion").get()}") { isTransitive = false }
    paperCheck("net.dv8tion:JDA:6.7.0")
}
val compilePaperCheck by tasks.registering(JavaCompile::class) {
    source = sourceSets.main.get().java
    classpath = paperCheck
    destinationDirectory.set(layout.buildDirectory.dir("classes/paperCheck"))
}
tasks.check { dependsOn(compilePaperCheck) }

tasks.test {
    useJUnitPlatform()
}
