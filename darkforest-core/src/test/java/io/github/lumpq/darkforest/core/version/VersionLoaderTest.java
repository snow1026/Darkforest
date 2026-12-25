package io.github.lumpq.darkforest.core.version;

import io.github.lumpq.snowlib.MinecraftVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
    void disablesNameTagsForOtherVersionLines() throws Exception {
        assertEquals("baseline", load("26.4").id());
        assertNull(load("1.21.9").nameTags());
    }

    @Test
    void disablesNameTagsWhenJavaIsTooOld() throws Exception {
        assertEquals("baseline", load("27.1").id());
    }

    @Test
    void skipsServersWithoutMojangNames() {
        assertEquals("baseline", VersionLoader.load(MinecraftVersion.parse("26.3"), false, LOG).id());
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

    public static final class Old implements VersionProvider {
        @Override public VersionBridge create() { return new VersionBridge("old", null); }
    }

    public static final class New implements VersionProvider {
        @Override public VersionBridge create() { return new VersionBridge("new", null); }
    }
}
