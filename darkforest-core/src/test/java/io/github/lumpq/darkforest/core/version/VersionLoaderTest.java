package io.github.lumpq.darkforest.core.version;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class VersionLoaderTest {
    private static final Logger LOG = Logger.getAnonymousLogger();
    @TempDir Path root;

    @Test
    void picksExactThenClosestLowerPatchInTheSameLine() throws Exception {
        assertEquals("old", load("26.3").id());
        assertEquals("new", load("26.3.2").id());
        assertEquals("new", load("26.3.5").id());
        assertEquals("old", load("26.3.1").id());
    }

    @Test
    void refusesOtherVersionLinesAndListsSupportedOnes() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> load("26.4"));
        assertTrue(error.getMessage().contains("26.3, 26.3.2, 27.1"), error.getMessage());
        assertThrows(IllegalStateException.class, () -> load("1.21.9"));
    }

    @Test
    void explainsWhenJavaIsTooOld() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> load("27.1"));
        assertTrue(error.getMessage().contains("Java 99"), error.getMessage());
    }

    @Test
    void comparesAndParsesVersions() {
        assertTrue(MinecraftVersion.parse("1.21.10").compareTo(MinecraftVersion.parse("1.21.9")) > 0);
        assertEquals("26.3", MinecraftVersion.parse("26.3").toString());
        assertThrows(IllegalArgumentException.class, () -> MinecraftVersion.parse("26/3"));
    }

    private VersionBridge load(String version) throws Exception {
        Path index = root.resolve(VersionLoader.INDEX);
        Files.createDirectories(index.getParent());
        Files.writeString(index, """
                # 주석과 빈 줄은 무시

                %1$s$Old 26.3 21
                %1$s$New 26.3.2 21
                %1$s$Old 27.1 99
                """.formatted(VersionLoaderTest.class.getName()));
        try (URLClassLoader loader = new URLClassLoader(new URL[]{root.toUri().toURL()}, getClass().getClassLoader())) {
            return VersionLoader.load(MinecraftVersion.parse(version), LOG, loader, 25);
        }
    }

    private static VersionBridge bridge(String id) {
        VersionBridge.Builder builder = VersionBridge.builder(id);
        for (var method : VersionBridge.Builder.class.getMethods()) {
            if (method.getParameterCount() != 1 || method.getReturnType() != VersionBridge.Builder.class) continue;
            Class<?> type = method.getParameterTypes()[0];
            try {
                method.invoke(builder, Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) -> null));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        return builder.build();
    }

    public static final class Old implements VersionProvider {
        @Override public VersionBridge create() { return bridge("old"); }
    }

    public static final class New implements VersionProvider {
        @Override public VersionBridge create() { return bridge("new"); }
    }
}
