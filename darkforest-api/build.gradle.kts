import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavadocJar

plugins {
    `java-library`
    id("com.vanniktech.maven.publish") version "0.37.0"
}

dependencies {
    val spigotApi = "org.spigotmc:spigot-api:${providers.gradleProperty("spigotApiVersion").get()}"
    compileOnly(spigotApi)
    testImplementation(spigotApi)
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

tasks.javadoc {
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        charSet = "UTF-8"
        locale = "ko_KR"
        addStringOption("Xdoclint:all,-missing", "-quiet")
        // 공개 API의 주석이 빠지거나 깨지면 배포 전에 빌드에서 드러나게 함
        addBooleanOption("Werror", true)
    }
}

mavenPublishing {
    configure(JavaLibrary(javadocJar = JavadocJar.Javadoc(), sourcesJar = true))
    publishToMavenCentral()
    // Maven Central은 서명이 필수. 키가 없어도 publishToMavenLocal은 쓸 수 있게 함
    if (providers.gradleProperty("signingInMemoryKey").isPresent || providers.gradleProperty("signing.keyId").isPresent) {
        signAllPublications()
    }
    coordinates(project.group.toString(), "darkforest-api", project.version.toString())
    pom {
        name.set("Darkforest API")
        description.set("Paper, Spigot, Folia에서 Darkforest의 강화, 랜덤 인챈트, 가문, 아바타를 다루는 애드온 API")
        url.set("https://github.com/snow1026/Darkforest")
        inceptionYear.set("2026")
        licenses {
            license {
                name.set("Apache License 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }
        developers {
            developer {
                id.set("snow1026")
                name.set("snow1026")
                url.set("https://github.com/snow1026")
            }
        }
        scm {
            url.set("https://github.com/snow1026/Darkforest")
            connection.set("scm:git:https://github.com/snow1026/Darkforest.git")
            developerConnection.set("scm:git:ssh://git@github.com/snow1026/Darkforest.git")
        }
    }
}
