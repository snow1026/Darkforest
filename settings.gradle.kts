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
    "darkforest-plugin"
)
