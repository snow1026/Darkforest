pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

rootProject.name = "Darkforest"

include(
    "darkforest-api",
    "darkforest-core",
    "darkforest-plugin",
    "mappings",
    "mappings:v1_21_9",
    "mappings:v1_21_10",
    "mappings:v1_21_11",
    "mappings:v26_1",
    "mappings:v26_1_2",
    "mappings:v26_2",
    "mappings:v26_3",
    "mappings:v26_4"
)
