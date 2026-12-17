plugins {
    base
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24" apply false
}

providers.gradleProperty("releaseVersion").orNull?.let { version = it }

allprojects {
    group = rootProject.group
    version = rootProject.version

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

tasks.register("test") {
    description = ""
    dependsOn(":darkforest-common:test")
    dependsOn(":darkforest-api:test")
    dependsOn(":darkforest-core:test")
}

tasks.named("build") {
    dependsOn(subprojects.filter { it.childProjects.isEmpty() }.map { "${it.path}:build" })
}
