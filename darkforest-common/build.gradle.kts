plugins {
    id("java-library")
    id("maven-publish")
}

dependencies {
    api(project(":darkforest-api"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.named<org.gradle.api.tasks.compile.JavaCompile>("compileJava") {
    source(rootProject.file("darkforest-core/src/main/java"))
    include(
        "io/github/lumpq/darkforest/common/math/Expr.java",
        "io/github/lumpq/darkforest/common/cost/CostScaling.java",
        "io/github/lumpq/darkforest/enchant/engine/CountCurve.java"
    )
}

tasks.named<org.gradle.api.tasks.compile.JavaCompile>("compileTestJava") {
    source(rootProject.file("darkforest-core/src/test/java"))
    include(
        "io/github/lumpq/darkforest/common/math/ExprTest.java",
        "io/github/lumpq/darkforest/common/cost/CostScalingTest.java",
        "io/github/lumpq/darkforest/enchant/engine/CountCurveTest.java"
    )
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
    withSourcesJar()
}

tasks.named<org.gradle.jvm.tasks.Jar>("sourcesJar") {
    from(rootProject.file("darkforest-core/src/main/java")) {
        include(
            "io/github/lumpq/darkforest/common/math/Expr.java",
            "io/github/lumpq/darkforest/common/cost/CostScaling.java",
            "io/github/lumpq/darkforest/enchant/engine/CountCurve.java"
        )
    }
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
