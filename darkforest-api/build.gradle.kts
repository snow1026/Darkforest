plugins {
    id("java-library")
    id("maven-publish")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.4.build.+")
    compileOnly("io.netty:netty-transport:4.2.7.Final")
    testCompileOnly("io.papermc.paper:paper-api:26.4.build.+")
    testImplementation("io.papermc.paper:paper-api:26.4.build.+")
    testRuntimeOnly("io.netty:netty-transport:4.2.7.Final")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
    withSourcesJar()
}


publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = "darkforest-api"
            pom {
                name.set("Darkforest API")
                description.set("Public API for Darkforest Minecraft server add-ons")
                url.set("https://github.com/snow1026/Darkforest")
                licenses {
                    license {
                        name.set("Apache License, Version 2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                    }
                }
                scm {
                    connection.set("scm:git:https://github.com/snow1026/Darkforest.git")
                    developerConnection.set("scm:git:ssh://git@github.com/snow1026/Darkforest.git")
                    url.set("https://github.com/snow1026/Darkforest")
                }
            }
        }
    }
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/snow1026/Darkforest")
            credentials {
                username = providers.gradleProperty("gpr.user").orElse(providers.environmentVariable("GITHUB_ACTOR")).orNull ?: ""
                password = providers.gradleProperty("gpr.key").orElse(providers.environmentVariable("GITHUB_TOKEN")).orNull ?: ""
            }
        }
    }
}

tasks.test {
    useJUnitPlatform()
}
