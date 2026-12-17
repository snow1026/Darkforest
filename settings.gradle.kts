pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

rootProject.name = "Darkforest"

include(
    "darkforest-common",
    "darkforest-api",
    "darkforest-core",
    "darkforest-plugin",
    "mappings",
    "mappings:paper:mc1_21_11",
    "mappings:paper:mc26_1_1",
    "mappings:paper:mc26_1",
    "mappings:paper:mc26_2",
    "mappings:paper:mc26_3",
    "mappings:paper:mc26_4"
)
