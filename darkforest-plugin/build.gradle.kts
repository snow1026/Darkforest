plugins {
    java
    id("io.papermc.paperweight.userdev")
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

val portableLibraries by configurations.creating

dependencies {
    compileOnly(project(":darkforest-core"))
    implementation(project(":darkforest-api"))
    paperweight.paperDevBundle("26.3.build.+")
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

val apiBuildDirectory = project(":darkforest-api").layout.buildDirectory
val coreBuildDirectory = project(":darkforest-core").layout.buildDirectory
val mappingsBuildDirectory = project(":mappings").layout.buildDirectory
val processedPluginResources = layout.buildDirectory.dir("resources/main")
val mappingProjects = listOf(
    ":mappings:v1_21_9",
    ":mappings:v1_21_10",
    ":mappings:v1_21_11",
    ":mappings:v26_1",
    ":mappings:v26_1_2",
    ":mappings:v26_2",
    ":mappings:v26_3",
    ":mappings:v26_4"
).map { project(it) }

tasks.jar {
    archiveBaseName.set("Darkforest")
    dependsOn("classes", ":darkforest-core:classes", ":darkforest-api:classes", ":mappings:classes",
            mappingProjects.map { "${it.path}:classes" })
    from(coreBuildDirectory.dir("classes/java/main"))
    from(layout.buildDirectory.dir("classes/java/main"))
    from(apiBuildDirectory.dir("classes/java/main"))
    from(mappingsBuildDirectory.dir("classes/java/main"))
    from(apiBuildDirectory.dir("resources/main"))
    from(mappingsBuildDirectory.dir("resources/main"))
    from(mappingProjects.map { it.layout.buildDirectory.dir("classes/java/main") })
    from(mappingProjects.map { it.layout.buildDirectory.dir("resources/main") })
    from({ portableLibraries.files.map { if (it.isDirectory) it else zipTree(it) } })
    exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "module-info.class")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.runServer {
    minecraftVersion("26.3")
    jvmArgs("-Xms2G", "-Xmx2G")
}
