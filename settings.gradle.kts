pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

rootProject.name = "Darkforest"

include(":darkforest-api", ":darkforest-core", ":darkforest-plugin")
include(":mappings:platform:spigot", ":mappings:platform:paper", ":mappings:platform:folia")

// mappings/version 아래 폴더는 build.gradle.kts만 있으면 자동으로 모듈이 됨
file("mappings/version")
    .listFiles { f -> f.isDirectory && f.resolve("build.gradle.kts").exists() }
    ?.sortedBy { it.name }
    ?.forEach { include(":mappings:version:${it.name}") }
