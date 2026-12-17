plugins {
    id("java-library")
}

repositories {
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
}

dependencies {
    api(project(":darkforest-common"))
    compileOnly("org.spigotmc:spigot-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly(platform("net.kyori:adventure-bom:5.2.0"))
    compileOnly("net.kyori:adventure-api")
    compileOnly("net.kyori:adventure-text-minimessage")
    compileOnly("net.kyori:adventure-text-serializer-gson")
    compileOnly("net.kyori:adventure-text-serializer-legacy")
    compileOnly("net.kyori:adventure-text-serializer-plain")
    compileOnly("net.dv8tion:JDA:6.7.0")
}

sourceSets.named("main") {
    java.setSrcDirs(listOf(rootProject.file("darkforest-core/src/main/java")))
    java.exclude(
        "io/github/lumpq/darkforest/common/math/Expr.java",
        "io/github/lumpq/darkforest/common/cost/CostScaling.java",
        "io/github/lumpq/darkforest/enchant/engine/CountCurve.java"
    )
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}
