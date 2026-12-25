package io.github.lumpq.darkforest;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.*;

/** JAR에 담기는 설정과 텍스처가 서로 맞는지 확인합니다. */
class ResourcesTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final int MARGIN = 12;

    @Test
    void everyConfiguredTextureExists() throws Exception {
        try (Stream<Path> files = Files.walk(RESOURCES)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".yml")).toList()) {
                YamlConfiguration yaml = new YamlConfiguration();
                yaml.load(file.toFile());
                for (String key : yaml.getKeys(true)) {
                    if (!key.endsWith(".texture")) continue;
                    assertTrue(Files.exists(RESOURCES.resolve("textures/" + yaml.getString(key) + ".png")), file + " " + key);
                }
            }
        }
    }

    @Test
    void backgroundsMatchTheirWindowSize() throws Exception {
        assertBackground("enhance", YamlConfiguration.loadConfiguration(RESOURCES.resolve("enhance.yml").toFile()).getInt("gui.rows"));
        assertBackground("enchant", YamlConfiguration.loadConfiguration(RESOURCES.resolve("enchant.yml").toFile()).getInt("gui.rows"));
        for (int rows = 2; rows <= 6; rows++) assertBackground("lock_" + rows, rows);
        YamlConfiguration pylon = YamlConfiguration.loadConfiguration(RESOURCES.resolve("pylon.yml").toFile());
        for (String name : pylon.getConfigurationSection("pylon-menu").getKeys(false)) {
            var window = pylon.getConfigurationSection("pylon-menu." + name);
            int rows = window.getInt("design.rows");
            assertBackground(window.getString("design.name").substring("gui/".length()), rows);
            if (!name.equals("storage")) assertEquals(window.getInt("rows"), rows, name + ": 배경과 창의 줄 수");
        }
    }

    private static void assertBackground(String name, int rows) throws IOException {
        BufferedImage image = ImageIO.read(RESOURCES.resolve("textures/gui/" + name + ".png").toFile());
        assertEquals(176 + MARGIN * 2, image.getWidth(), name);
        assertEquals(114 + rows * 18 + MARGIN * 2, image.getHeight(), name);
        assertTrue(image.getHeight() <= 256, name + ": 리소스팩 글자 이미지는 256픽셀까지");
    }

    /** 메뉴의 기능마다 스위치와 버튼이 있고 버튼 위치가 겹치지 않음 */
    @Test
    void everyPylonFeatureHasSwitchAndButton() {
        YamlConfiguration pylon = YamlConfiguration.loadConfiguration(RESOURCES.resolve("pylon.yml").toFile());
        java.util.Set<String> ids = java.util.Arrays.stream(io.github.lumpq.darkforest.pylon.PylonFeature.values()).map(io.github.lumpq.darkforest.pylon.PylonFeature::id).collect(java.util.stream.Collectors.toSet());
        assertEquals(ids, pylon.getConfigurationSection("pylon.features").getKeys(false));
        assertEquals(ids, pylon.getConfigurationSection("pylon-menu.main.items").getKeys(false));
        java.util.Set<Integer> slots = new java.util.HashSet<>();
        for (String id : ids) {
            int slot = pylon.getInt("pylon-menu.main.items." + id + ".slot", -1);
            assertTrue(slot >= 0 && slot < pylon.getInt("pylon-menu.main.rows") * 9 && slots.add(slot), id);
        }
        for (String type : pylon.getStringList("pylon.log.types")) assertTrue(pylon.contains("pylon-menu.log.entries." + type), type);
    }

    @Test
    void itemTexturesAreSquare() throws Exception {
        try (Stream<Path> files = Files.list(RESOURCES.resolve("textures/item"))) {
            for (Path file : files.toList()) {
                BufferedImage image = ImageIO.read(file.toFile());
                assertEquals(16, image.getWidth(), file.toString());
                assertEquals(16, image.getHeight(), file.toString());
            }
        }
    }

    @Test
    void pluginRunsOnAllPlatformsWithSnowLibrary() {
        YamlConfiguration plugin = YamlConfiguration.loadConfiguration(RESOURCES.resolve("plugin.yml").toFile());
        assertEquals(List.of("SnowLibrary"), plugin.getStringList("depend"));
        assertTrue(plugin.getBoolean("folia-supported"));
        assertFalse(plugin.contains("commands"), "명령어는 SnowLib으로 등록함");
    }
}
