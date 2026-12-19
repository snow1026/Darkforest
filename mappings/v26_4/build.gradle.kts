plugins {
    `java-library`
    id("io.papermc.paperweight.userdev")
}

dependencies {
    implementation(project(":mappings"))
    paperweight.paperDevBundle("26.4.build.+")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}
