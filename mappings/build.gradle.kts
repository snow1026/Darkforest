plugins {
    `java-library`
}

dependencies {
    api(project(":darkforest-api"))
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    compileOnly("io.netty:netty-transport:4.2.7.Final")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.test {
    useJUnitPlatform()
}
