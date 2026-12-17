import org.gradle.jvm.tasks.Jar

plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

val portableLibraries by configurations.creating
val foliaLibraries by configurations.creating {
    exclude(group = "net.kyori", module = "adventure-api")
}

dependencies {
    implementation(project(":darkforest-common"))
    implementation(project(":darkforest-api"))
    implementation(project(":mappings"))
    compileOnly("io.papermc.paper:paper-api:26.4.build.+")
    portableLibraries("net.dv8tion:JDA:6.7.0")
    portableLibraries(platform("net.kyori:adventure-bom:5.2.0"))
    portableLibraries("net.kyori:adventure-text-minimessage")
    portableLibraries("net.kyori:adventure-text-serializer-gson")
    portableLibraries("net.kyori:adventure-text-serializer-legacy")
    portableLibraries("net.kyori:adventure-text-serializer-plain")
    foliaLibraries("net.dv8tion:JDA:6.7.0")
    foliaLibraries(platform("net.kyori:adventure-bom:5.2.0"))
    foliaLibraries("net.kyori:adventure-text-minimessage")
    foliaLibraries("net.kyori:adventure-text-serializer-gson")
    foliaLibraries("net.kyori:adventure-text-serializer-legacy")
    foliaLibraries("net.kyori:adventure-text-serializer-plain")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

val mappingsBuildDirectory = project(":mappings").layout.buildDirectory
val commonBuildDirectory = project(":darkforest-common").layout.buildDirectory
val apiBuildDirectory = project(":darkforest-api").layout.buildDirectory
val defaultCoreBuildDirectory = project(":darkforest-core:paper:mc26_4").layout.buildDirectory
val processedPluginResources = layout.buildDirectory.dir("resources/main")
val spigotCoreClasses = project(":darkforest-core:spigot").layout.buildDirectory.dir("classes/java/main")
val foliaCoreClasses = project(":darkforest-core:folia").layout.buildDirectory.dir("classes/java/main")
fun Jar.includePortablePlugin(
    coreClasses: Provider<org.gradle.api.file.Directory>,
    coreTask: String,
    libraries: org.gradle.api.artifacts.Configuration
) {
    dependsOn("classes", coreTask, ":darkforest-api:classes", ":darkforest-common:classes")
    from(coreClasses)
    from(layout.buildDirectory.dir("classes/java/main"))
    from(apiBuildDirectory.dir("classes/java/main"))
    from(commonBuildDirectory.dir("classes/java/main"))
    from(apiBuildDirectory.dir("resources/main"))
    from({ libraries.files.map { if (it.isDirectory) it else zipTree(it) } })
    dependsOn("processResources")
    from(processedPluginResources)
    exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "module-info.class")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.register<Jar>("spigotJar") {
    archiveBaseName.set("Darkforest")
    archiveClassifier.set("spigot-1.21.11")
    includePortablePlugin(spigotCoreClasses, ":darkforest-core:spigot:classes", portableLibraries)
}

tasks.register<Jar>("foliaJar") {
    archiveBaseName.set("Darkforest")
    archiveClassifier.set("folia-1.21.11")
    includePortablePlugin(foliaCoreClasses, ":darkforest-core:folia:classes", foliaLibraries)
}

tasks.jar {
    archiveBaseName.set("Darkforest")
    dependsOn("classes")
    dependsOn(":darkforest-core:paper:mc26_4:classes")
    dependsOn(":darkforest-api:classes")
    dependsOn(":darkforest-common:classes")
    dependsOn(":mappings:classes")
    dependsOn(":mappings:paper:mc26_4:classes")
    from(defaultCoreBuildDirectory.dir("classes/java/main"))
    from(layout.buildDirectory.dir("classes/java/main"))
    from(apiBuildDirectory.dir("classes/java/main"))
    from(commonBuildDirectory.dir("classes/java/main"))
    from(apiBuildDirectory.dir("resources/main"))
    from(mappingsBuildDirectory.dir("classes/java/main"))
    from(mappingsBuildDirectory.dir("resources/main"))
    from(project(":mappings:paper:mc26_4").layout.buildDirectory.dir("classes/java/main"))
    from(project(":mappings:paper:mc26_4").layout.buildDirectory.dir("resources/main"))
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    filesMatching("plugin.yml") {
        expand(props)
    }
}

val supportedPaperVersions = listOf(
    Triple("1.21.11", "mc1_21_11", "mc1_21_11"),
    Triple("26.1.1", "mc26_1_1", "mc26_1_1"),
    Triple("26.1.2", "mc26_1", "mc26_1"),
    Triple("26.2", "mc26_2", "mc26_2"),
    Triple("26.3", "mc26_3", "mc26_3"),
    Triple("26.4", "mc26_4", "mc26_4")
)
val versionedPluginJars = supportedPaperVersions.map { (minecraftVersion, moduleName, coreModuleName) ->
    val adapterClasses = layout.projectDirectory.dir("../mappings/paper/$moduleName/build/classes/java/main")
    val adapterResources = layout.projectDirectory.dir("../mappings/paper/$moduleName/build/resources/main")
    val coreClasses = layout.projectDirectory.dir("../darkforest-core/paper/$coreModuleName/build/classes/java/main")
    val taskName = "paper${minecraftVersion.filter(Char::isLetterOrDigit)}Jar"
    tasks.register<Jar>(taskName) {
        description = ""
        archiveBaseName.set("Darkforest")
        archiveClassifier.set("paper-$minecraftVersion")
        dependsOn("classes")
        dependsOn(":darkforest-core:paper:$coreModuleName:classes", ":mappings:classes",
                ":mappings:paper:$moduleName:classes", ":darkforest-api:classes", ":darkforest-common:classes")
        from(coreClasses)
        from(layout.buildDirectory.dir("classes/java/main"))
        from(apiBuildDirectory.dir("classes/java/main"))
        from(commonBuildDirectory.dir("classes/java/main"))
        from(apiBuildDirectory.dir("resources/main"))
        from(mappingsBuildDirectory.dir("classes/java/main"))
        from(mappingsBuildDirectory.dir("resources/main"))
        from(adapterClasses)
        from(adapterResources)
        dependsOn("processResources")
        from(processedPluginResources)
    }
}

tasks.named("assemble") {
    dependsOn(versionedPluginJars, "spigotJar", "foliaJar")
}

tasks.runServer {
    minecraftVersion("26.3")
    jvmArgs("-Xms2G", "-Xmx2G")
}
