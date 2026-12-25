import io.papermc.paperweight.userdev.ReobfArtifactConfiguration

plugins {
    id("io.papermc.paperweight.userdev")
}

// nms-versions 한 줄: <Provider 클래스> <시작 버전> <Java>
val (_, since, release) = file("src/main/resources/META-INF/darkforest/nms-versions")
    .readText().trim().split(Regex("\\s+"))

dependencies {
    compileOnly(project(":darkforest-core"))
    compileOnly(project(":mappings:platform:paper"))
    paperweight.paperDevBundle(providers.gradleProperty("paperBundle26_1_2").get())
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(release.toInt()))
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(release.toInt())
}

if (since.startsWith("1.")) {
    paperweight.reobfArtifactConfiguration = ReobfArtifactConfiguration.MOJANG_PRODUCTION
}
