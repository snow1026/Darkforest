import xyz.jpenilla.runpaper.task.RunServer

plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
    id("xyz.jpenilla.run-paper") version "3.2.0"
}

val snowlib = providers.gradleProperty("snowlibVersion").get()

// Java 25용 버전 모듈도 JAR에 담을 수 있게 함. 이 모듈 자체는 Java 21 바이트코드로 컴파일됨
listOf("compileClasspath", "runtimeClasspath", "testCompileClasspath", "testRuntimeClasspath").forEach {
    configurations.named(it) {
        attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
    }
}

dependencies {
    implementation(project(":darkforest-api"))
    implementation(project(":darkforest-core"))
    findProject(":mappings:platform")?.subprojects.orEmpty().forEach { implementation(project(it.path)) }
    findProject(":mappings:version")?.subprojects.orEmpty().forEach { implementation(project(it.path)) }
    implementation("net.dv8tion:JDA:6.7.0") {
        exclude(group = "org.slf4j", module = "slf4j-api") // 서버가 제공함
        exclude(group = "club.minnced", module = "opus-java") // 음성 기능 미사용
        exclude(group = "com.google.code.findbugs", module = "jsr305")
        exclude(group = "com.google.errorprone", module = "error_prone_annotations")
        exclude(group = "org.jetbrains", module = "annotations")
    }
    compileOnly("org.spigotmc:spigot-api:${providers.gradleProperty("spigotApiVersion").get()}")
    compileOnly("io.github.snow1026:snowlib-api:${snowlib}")

    testImplementation("org.spigotmc:spigot-api:${providers.gradleProperty("spigotApiVersion").get()}")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

runPaper.folia.registerTask()

tasks {
    jar { enabled = false }

    shadowJar {
        archiveBaseName.set("Darkforest")
        archiveClassifier.set("")
        destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))
        manifest {
            // 버전 모듈이 Mojang 이름으로 컴파일되므로 Paper가 Spigot 이름으로 보고 다시 매핑하지 않게 함
            attributes("paperweight-mappings-namespace" to "mojang")
        }
        duplicatesStrategy = DuplicatesStrategy.INCLUDE // 없으면 아래 병합 전에 첫 파일만 남음
        mergeServiceFiles()
        mergeServiceFiles("META-INF/darkforest") // 버전 모듈들의 nms-versions를 하나로 합침
        exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "META-INF/*.kotlin_module", "module-info.class", "META-INF/versions/*/module-info.class")
        // 함께 담는 라이브러리의 라이선스. JDA의 라이브러리를 바꾸면 THIRD-PARTY.txt도 고침
        from("licenses") { into("META-INF/licenses") }
        listOf("LICENSE", "LICENSE.txt", "NOTICE", "NOTICE.txt").forEach { append("META-INF/$it", "\n\n") }

        val lib = "io.github.lumpq.darkforest.lib"
        relocate("net.dv8tion", "$lib.discord")
        relocate("gnu.trove", "$lib.trove")
        relocate("com.fasterxml.jackson", "$lib.jackson")
        relocate("com.google.crypto.tink", "$lib.tink")
        relocate("com.google.protobuf", "$lib.protobuf")
        relocate("com.google.gson", "$lib.gson")
        relocate("com.neovisionaries", "$lib.websocket")
        relocate("okhttp3", "$lib.okhttp")
        relocate("okio", "$lib.okio")
        relocate("kotlin", "$lib.kotlin")
        relocate("org.jetbrains", "$lib.jetbrains")
        relocate("org.apache.commons.collections4", "$lib.collections4")
    }

    assemble { dependsOn(shadowJar) }

    test { useJUnitPlatform() }

    // ./gradlew runServer -Pmc=1.21.11 : 방금 빌드한 플러그인과 SnowLibrary를 넣어 Paper 테스트 서버를 켬
    // ./gradlew runFolia  -Pmc=1.21.11 : 같은 방법으로 Folia 테스트 서버를 켬
    withType<RunServer>().configureEach {
        val mc = providers.gradleProperty("mc").getOrElse("26.3")
        require(Regex("\\d+\\.\\d+(\\.\\d+)?").matches(mc)) { "-Pmc에는 1.21.11 같은 Minecraft 버전을 적으세요: $mc" }
        minecraftVersion(mc)
        runDirectory.set(rootProject.layout.projectDirectory.dir(".server/${if (name == "runFolia") "folia-" else ""}$mc")) // 버전마다 월드와 설정을 따로 보관
        javaLauncher.set(project.javaToolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(if (mc.startsWith("1.")) 21 else 25))
        })
        downloadPlugins { github("snow1026", "SnowLib", "v$snowlib", "SnowLibrary-$snowlib.jar") }
        jvmArgs("-Xms2G", "-Xmx2G", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
    }

    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }
}
