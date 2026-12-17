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
    "darkforest-core:spigot",
    "darkforest-core:folia",
    "mappings",
    "mappings:paper:mc1_21_11",
    "mappings:paper:mc26_1_1",
    "mappings:paper:mc26_1",
    "mappings:paper:mc26_2",
    "mappings:paper:mc26_3",
    "mappings:paper:mc26_4",
    "darkforest-core:paper:mc1_21_11",
    "darkforest-core:paper:mc26_1_1",
    "darkforest-core:paper:mc26_1",
    "darkforest-core:paper:mc26_2",
    "darkforest-core:paper:mc26_3",
    "darkforest-core:paper:mc26_4"
)
