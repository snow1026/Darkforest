plugins {
    id("io.papermc.paperweight.userdev")
    `java-library`
}

dependencies {
    paperweight.paperDevBundle("26.1.2.build.+")
    compileOnly(project(":mappings"))
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}
