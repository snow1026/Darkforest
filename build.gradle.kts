plugins {
    base
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24" apply false
}

providers.gradleProperty("releaseVersion").orNull?.let { version = it }

subprojects {
    if (childProjects.isNotEmpty()) return@subprojects

    group = rootProject.group
    version = rootProject.version
    apply(plugin = "java-library")

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    }

    dependencyLocking {
        lockAllConfigurations()
    }

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xmaxerrs", "1000"))
        options.release.set(21) // 공통 모듈은 Java 21 바이트코드 (26.x 모듈만 25로 덮어씀)
    }

    // 의존성을 바꾼 뒤: ./gradlew resolveAndLockAll --write-locks
    tasks.register("resolveAndLockAll") {
        description = ""
        notCompatibleWithConfigurationCache("실행 중에 configuration을 직접 확인함")
        doFirst { require(gradle.startParameter.isWriteDependencyLocks) { "--write-locks 옵션이 필요합니다." } }
        doLast { configurations.filter { it.isCanBeResolved }.forEach { it.resolve() } }
    }
}

tasks.register("newVersion") {
    notCompatibleWithConfigurationCache("실행 중에 프로젝트 속성과 파일에 접근함")
    group = "darkforest"
    description = "기존 버전 모듈을 복사해 새 모듈 생성"
    doLast {
        fun required(name: String) = findProperty(name) as String? ?: error("-P$name=... 가 필요합니다.")
        val newId = required("id")
        val fromId = required("from")
        val since = required("since")
        val bundle = required("bundle") // gradle.properties의 속성 이름. 예: paperBundle26_5
        val javaRelease = findProperty("java") as String?

        val root = file("mappings/version")
        val source = root.resolve(fromId)
        check(source.isDirectory) { "$fromId 모듈이 없습니다." }
        val target = root.resolve(newId)
        check(!target.exists()) { "$newId 모듈이 이미 있습니다." }
        check(findProperty(bundle) != null) { "gradle.properties에 $bundle 을(를) 먼저 추가하세요." }

        source.walkTopDown()
            .onEnter { it.name != "build" && it.name != ".gradle" }
            .filter { it.isFile && it.name != "gradle.lockfile" }
            .forEach { file ->
                val out = target.resolve(file.relativeTo(source).path.replace(fromId, newId))
                out.parentFile.mkdirs()
                var text = file.readText().replace(fromId, newId)
                if (file.name == "build.gradle.kts") {
                    text = text.replace(Regex("gradleProperty\\(\"[^\"]+\"\\)"), "gradleProperty(\"$bundle\")")
                }
                if (file.name == "nms-versions") {
                    val parts = text.trim().split(Regex("\\s+"))
                    text = "${parts[0]} $since ${javaRelease ?: parts[2]}\n"
                }
                out.writeText(text)
            }
        println("생성됨: ${target.relativeTo(rootDir)}  (NameTagPackets에서 달라진 서버 내부 API를 수정하세요)")
    }
}
