package io.github.lumpq.darkforest.core.version;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * 서버 버전에 맞는 버전 모듈을 고릅니다.
 *
 * <p>정확히 일치하는 모듈이 없으면 같은 버전 계열(예: 26.3.x)에서 서버보다 낮은 가장 가까운 모듈을 사용합니다.
 * 이름표 패킷과 리소스팩 형식이 계열마다 다르므로 다른 계열의 모듈로는 대체하지 않습니다.
 */
public final class VersionLoader {
    static final String INDEX = "META-INF/darkforest/nms-versions";

    private record Entry(String provider, MinecraftVersion since, int java) {}

    private VersionLoader() {}

    public static VersionBridge load(MinecraftVersion server, Logger logger) {
        return load(server, logger, VersionLoader.class.getClassLoader(), Runtime.version().feature());
    }

    static VersionBridge load(MinecraftVersion server, Logger logger, ClassLoader loader, int runtimeJava) {
        List<Entry> entries = readIndex(loader);
        Entry chosen = entries.stream()
                .filter(e -> e.since().sameLine(server) && e.since().compareTo(server) <= 0)
                .max(Comparator.comparing(Entry::since))
                .orElseThrow(() -> new IllegalStateException("지원하지 않는 서버 버전입니다: Minecraft " + server
                        + " / 지원 버전: " + entries.stream().map(Entry::since).sorted()
                        .map(MinecraftVersion::toString).collect(Collectors.joining(", "))));
        if (chosen.java() > runtimeJava) {
            throw new IllegalStateException("Minecraft " + server + "에는 Java " + chosen.java()
                    + " 이상이 필요합니다. 현재 Java " + runtimeJava);
        }
        if (!chosen.since().equals(server)) {
            logger.warning("Minecraft " + server + "에 정확히 일치하는 버전 모듈이 없어 " + chosen.since()
                    + " 모듈을 사용합니다. 호환성을 보장할 수 없습니다.");
        }
        try {
            return Class.forName(chosen.provider(), true, loader).asSubclass(VersionProvider.class)
                    .getDeclaredConstructor().newInstance().create();
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            throw new IllegalStateException("버전 모듈을 불러오지 못했습니다: " + chosen.provider(), e);
        }
    }

    /** 한 줄: {@code <Provider 클래스> <시작 버전> <Java>}. 통합 JAR에서는 모든 모듈의 줄이 한 파일로 합쳐짐 */
    private static List<Entry> readIndex(ClassLoader loader) {
        List<Entry> entries = new ArrayList<>();
        try {
            Enumeration<URL> urls = loader.getResources(INDEX);
            while (urls.hasMoreElements()) {
                URLConnection connection = urls.nextElement().openConnection();
                connection.setUseCaches(false); // JAR 교체 후 리로드해도 이전 내용이 남지 않게 함
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                    for (String line : reader.lines().map(String::trim).toList()) {
                        if (line.isEmpty() || line.startsWith("#")) continue;
                        String[] part = line.split("\\s+");
                        if (part.length != 3) throw new IllegalStateException("버전 모듈 목록 형식 오류: " + line);
                        entries.add(new Entry(part[0], MinecraftVersion.parse(part[1]), Integer.parseInt(part[2])));
                    }
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("버전 모듈 목록을 읽지 못했습니다.", e);
        }
        return entries;
    }
}
