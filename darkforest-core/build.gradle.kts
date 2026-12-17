plugins {
    id("java-library")
    id("maven-publish")
}

repositories {
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
}

dependencies {
    api(project(":darkforest-api"))
    api(project(":darkforest-common"))
    compileOnly("org.spigotmc:spigot-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly(platform("net.kyori:adventure-bom:5.2.0"))
    compileOnly("net.kyori:adventure-api")
    compileOnly("net.kyori:adventure-text-minimessage")
    compileOnly("net.kyori:adventure-text-serializer-gson")
    compileOnly("net.kyori:adventure-text-serializer-legacy")
    compileOnly("net.kyori:adventure-text-serializer-plain")
    compileOnly("net.dv8tion:JDA:6.7.0")
    testImplementation("org.spigotmc:spigot-api:1.21.11-R0.1-SNAPSHOT")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

sourceSets.named("main") {
    java.exclude(
        "io/github/lumpq/darkforest/common/math/Expr.java",
        "io/github/lumpq/darkforest/common/cost/CostScaling.java",
        "io/github/lumpq/darkforest/enchant/engine/CountCurve.java"
    )
}

sourceSets.named("test") {
    java.exclude(
        "io/github/lumpq/darkforest/common/math/ExprTest.java",
        "io/github/lumpq/darkforest/common/cost/CostScalingTest.java",
        "io/github/lumpq/darkforest/enchant/engine/CountCurveTest.java"
    )
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
    withSourcesJar()
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = "darkforest-core"
            pom {
                name.set("Darkforest Core")
                description.set("Darkforest public extension contracts and engine implementation")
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
