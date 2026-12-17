plugins {
    id("io.papermc.paperweight.userdev")
    `java-library`
}

dependencies {
    paperweight.paperDevBundle("26.1.1.build.+")
    api(project(":darkforest-common"))
    compileOnly("net.dv8tion:JDA:6.7.0")
    compileOnly(project(":mappings"))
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
