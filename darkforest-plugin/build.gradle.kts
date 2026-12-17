plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

val portableLibraries by configurations.creating

dependencies {
    compileOnly(project(":darkforest-core"))
    implementation(project(":darkforest-common"))
    implementation(project(":darkforest-api"))
    compileOnly("io.papermc.paper:paper-api:26.4.build.+")
    portableLibraries("net.dv8tion:JDA:6.7.0")
    portableLibraries(platform("net.kyori:adventure-bom:5.2.0"))
    portableLibraries("net.kyori:adventure-text-minimessage")
    portableLibraries("net.kyori:adventure-text-serializer-gson")
    portableLibraries("net.kyori:adventure-text-serializer-legacy")
    portableLibraries("net.kyori:adventure-text-serializer-plain")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

val commonBuildDirectory = project(":darkforest-common").layout.buildDirectory
val apiBuildDirectory = project(":darkforest-api").layout.buildDirectory
val coreBuildDirectory = project(":darkforest-core").layout.buildDirectory
val processedPluginResources = layout.buildDirectory.dir("resources/main")

tasks.jar {
    archiveBaseName.set("Darkforest")
    dependsOn("classes", ":darkforest-core:classes", ":darkforest-api:classes", ":darkforest-common:classes")
    from(coreBuildDirectory.dir("classes/java/main"))
    from(layout.buildDirectory.dir("classes/java/main"))
    from(apiBuildDirectory.dir("classes/java/main"))
    from(commonBuildDirectory.dir("classes/java/main"))
    from(apiBuildDirectory.dir("resources/main"))
    from({ portableLibraries.files.map { if (it.isDirectory) it else zipTree(it) } })
    exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "module-info.class")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.processResources {
    exclude("META-INF/services/io.github.lumpq.darkforest.mappings.PlatformMappingAdapter")
    val props = mapOf("version" to project.version)
    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.runServer {
    minecraftVersion("26.4")
    jvmArgs("-Xms2G", "-Xmx2G")
}
