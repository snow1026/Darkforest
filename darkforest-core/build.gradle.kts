dependencies {
    val paperApi = "io.papermc.paper:paper-api:${providers.gradleProperty("paperApiVersion").get()}"
    api(project(":darkforest-api"))
    compileOnly(paperApi)
    compileOnly("io.github.snow1026:snowlib-api:1.0.0") { isTransitive = false } // 선택 의존성. 서버의 SnowLibrary 플러그인이 제공함
    compileOnly("net.dv8tion:JDA:6.7.0")

    testImplementation(paperApi)
    testImplementation("net.dv8tion:JDA:6.7.0")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
