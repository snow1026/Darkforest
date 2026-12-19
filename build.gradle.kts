plugins {
    base
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24" apply false
}

providers.gradleProperty("releaseVersion").orNull?.let { version = it }

allprojects {
    group = rootProject.group
    version = rootProject.version

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

subprojects {
    plugins.withId("java") {
        extensions.configure<JavaPluginExtension> {
            targetCompatibility = JavaVersion.VERSION_25
        }
        configurations.matching { it.name.endsWith("Classpath") }.configureEach {
            attributes.attribute(
                org.gradle.api.attributes.java.TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE,
                JavaVersion.VERSION_25.majorVersion.toInt()
            )
        }
        tasks.withType<JavaCompile>().configureEach {
            options.release.set(21)
        }
    }
}

tasks.register("test") {
    dependsOn(":darkforest-api:test")
    dependsOn(":darkforest-core:test")
    dependsOn(":mappings:test")
    dependsOn(subprojects.filter { it.path.startsWith(":mappings:") && it.childProjects.isEmpty() }
        .map { "${it.path}:test" })
}

tasks.named("build") {
    dependsOn(subprojects.filter { it.childProjects.isEmpty() }.map { "${it.path}:build" })
}
