import com.vanniktech.maven.publish.Checksum

plugins {
    id("java-library")
    id("com.vanniktech.maven.publish") version "0.37.0"
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    compileOnly("io.netty:netty-transport:4.2.7.Final")
    testCompileOnly("io.papermc.paper:paper-api:26.3.build.+")
    testImplementation("io.papermc.paper:paper-api:26.3.build.+")
    testRuntimeOnly("io.netty:netty-transport:4.2.7.Final")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
    withSourcesJar()
}

mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    signAllPublications()
    coordinates(project.group.toString(), "darkforest-api", project.version.toString())
    checksums(Checksum.MD5, Checksum.SHA1, Checksum.SHA256, Checksum.SHA512)
    excludeSignatureChecksums(false)
    pom {
        name = "Darkforest API"
        description = "Public API for Darkforest Minecraft server add-ons"
        url = "https://github.com/snow1026/Darkforest"
        licenses {
            license {
                name = "Apache License, Version 2.0"
                url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
            }
        }
        developers {
            developer {
                id = "snow1026"
                name = "snow1026"
            }
        }
        scm {
            connection = "scm:git:https://github.com/snow1026/Darkforest.git"
            developerConnection = "scm:git:ssh://git@github.com/snow1026/Darkforest.git"
            url = "https://github.com/snow1026/Darkforest"
        }
    }
}

tasks.test {
    useJUnitPlatform()
}
