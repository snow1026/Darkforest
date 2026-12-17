plugins {
    id("io.papermc.paperweight.userdev")
    `java-library`
}

dependencies {
    paperweight.paperDevBundle("26.3.build.+")
    compileOnly(project(":mappings"))
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}
