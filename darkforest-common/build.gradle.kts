plugins {
    id("java-library")
    id("maven-publish")
}

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

sourceSets.named("main") {
    java.setSrcDirs(listOf(rootProject.file("darkforest-core/src/main/java")))
    java.include(
        "io/github/lumpq/darkforest/common/math/Expr.java",
        "io/github/lumpq/darkforest/common/cost/CostScaling.java",
        "io/github/lumpq/darkforest/enchant/engine/CountCurve.java"
    )
}

sourceSets.named("test") {
    java.setSrcDirs(listOf(rootProject.file("darkforest-core/src/test/java")))
    java.include(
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
            artifactId = "darkforest-common"
            pom {
                name.set("Darkforest Common")
                description.set("Minecraft-server-independent Darkforest utilities")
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
