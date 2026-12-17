plugins {
    id("io.papermc.paperweight.userdev")
    `java-library`
}

dependencies {
    paperweight.paperDevBundle("1.21.11-R0.1-SNAPSHOT")
    compileOnly(project(":mappings"))
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}
