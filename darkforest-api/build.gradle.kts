import com.vanniktech.maven.publish.Checksum

plugins {
    id("java-library")
    id("com.vanniktech.maven.publish") version "0.37.0"
}

dependencies {
    val paperApiVersion = providers.gradleProperty("paperApiVersion").get()
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    withSourcesJar()
}

mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    // Maven Central은 서명이 필수. 키가 없어도 publishToMavenLocal은 쓸 수 있게 함
    if (providers.gradleProperty("signingInMemoryKey").isPresent || providers.gradleProperty("signing.keyId").isPresent) {
        signAllPublications()
    }
    coordinates(project.group.toString(), "darkforest-api", project.version.toString())
    checksums(Checksum.MD5, Checksum.SHA1, Checksum.SHA256, Checksum.SHA512)
    excludeSignatureChecksums(false)
    pom {
        name = "Darkforest API"
        description = "Darkforest 애드온을 위한 강화, 랜덤 인챈트, 비용 API"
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
