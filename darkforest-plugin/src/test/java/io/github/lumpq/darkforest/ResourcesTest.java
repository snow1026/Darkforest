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
        assertBackground("dismantle", YamlConfiguration.loadConfiguration(RESOURCES.resolve("items.yml").toFile()).getInt("materials.dismantle.menu.rows"));
        for (int rows = 2; rows <= 6; rows++) assertBackground("lock_" + rows, rows);
        YamlConfiguration pylon = YamlConfiguration.loadConfiguration(RESOURCES.resolve("pylon.yml").toFile());
        for (String name : pylon.getConfigurationSection("pylon-menu").getKeys(false)) {
            if (name.equals("upgrade")) continue;
            var window = pylon.getConfigurationSection("pylon-menu." + name);
            if (!window.contains("design.rows")) continue; // 줄 수에 맞춰 고르는 배경은 아래에서 확인
            int rows = window.getInt("design.rows");
            assertBackground(window.getString("design.name").substring("gui/".length()), rows);
            assertEquals(window.getInt("rows"), rows, name + ": 배경과 창의 줄 수");
        }
        assertBackground("pylon_menu_4", 4);
        assertBackground("pylon_tree_6", 6);
        assertBackground("pylon_level_3", 3);
        for (int rows = 1; rows <= 6; rows++) assertBackground("pylon_storage_" + rows, rows);
        for (int rows = 1; rows <= 5; rows++) assertBackground("pylon_storage_nav_" + rows, rows + 1);
        assertBackground("pylon_shop_3", 3);
        assertBackground("pylon_alerts_3", 3);
        for (String phase : List.of("", "_charge", "_fail", "_rare", "_epic", "_legendary", "_mythic", "_genesis")) for (int frame = 0; frame < 8; frame++) assertBackground("rune_altar" + phase + frame + "_5", 5);
        for (int frame = 0; frame < 8; frame++) assertBackground("rune_engrave" + frame + "_5", 5);
        assertBackground("avatar_5", 5);
        assertBackground("admin_main_5", 5);
        assertBackground("admin_list_6", 6);
        assertBackground("admin_confirm_3", 3);
        // 글자 이미지는 오른쪽 끝의 투명한 열을 폭에서 빼므로, 끝 열에 픽셀이 있어야 제목이 밀리지 않음
        for (String name : List.of("pylon_menu_4", "pylon_storage_1", "pylon_storage_4", "pylon_storage_nav_3", "pylon_shop_3", "pylon_alerts_3", "avatar_5", "rune_altar0_5", "frame_rune", "admin_main_5", "admin_list_6", "admin_confirm_3", "frame_button", "frame_gold", "frame_locked", "pylon_tree_6", "pylon_level_3")) {
            BufferedImage image = ImageIO.read(RESOURCES.resolve("textures/gui/" + name + ".png").toFile());
            boolean filled = false;
            for (int y = 0; y < image.getHeight(); y++) filled |= image.getRGB(image.getWidth() - 1, y) >>> 24 != 0;
            assertTrue(filled, name);
        }
    }

    private static void assertBackground(String name, int rows) throws IOException {
        BufferedImage image = ImageIO.read(RESOURCES.resolve("textures/gui/" + name + ".png").toFile());
        assertEquals(176 + MARGIN * 2, image.getWidth(), name);
        assertEquals(114 + rows * 18 + MARGIN * 2, image.getHeight(), name);
        assertTrue(image.getHeight() <= 256, name + ": 리소스팩 글자 이미지는 256픽셀까지");
    }

    /** 그려 둔 아이템 그림이 모두 리소스팩에 등록되는지. 빠지면 게임에서 깨진 그림으로 보임 */
    @Test
    void everyItemTextureIsRegistered() throws Exception {
        var field = io.github.lumpq.darkforest.core.texture.Textures.class.getDeclaredField("ITEMS");
        field.setAccessible(true);
        java.util.Set<String> drawn = new java.util.TreeSet<>();
        try (Stream<Path> files = Files.list(RESOURCES.resolve("textures/item"))) {
            files.forEach(file -> drawn.add(file.getFileName().toString().replace(".png", "")));
        }
        assertEquals(drawn, new java.util.TreeSet<>((List<?>) field.get(null)).stream().map(String::valueOf).collect(java.util.stream.Collectors.toCollection(java.util.TreeSet::new)));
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
                String name = file.getFileName().toString();
                assertEquals(image.getHeight(), image.getWidth(), name);
                if (name.startsWith("fx_")) assertTrue(image.getWidth() <= 64, name); // 전투 효과
                else assertEquals(16, image.getWidth(), name);
            }
        }
    }

    /** 등급마다 설명창 배경과 테두리가 있고, 늘어나는 방식이 함께 적혀 있어야 함 */
    @Test
    void everyGradeHasTooltip() throws Exception {
        var grades = YamlConfiguration.loadConfiguration(RESOURCES.resolve("runes.yml").toFile()).getConfigurationSection("runes.grades").getKeys(false);
        assertEquals(6, grades.size());
        for (String grade : grades) for (String part : List.of("background", "frame")) {
            Path file = RESOURCES.resolve("textures/tooltip/rune_" + grade + "_" + part + ".png");
            assertEquals(100, ImageIO.read(file.toFile()).getWidth(), file.toString());
            assertTrue(Files.readString(Path.of(file + ".mcmeta")).contains("nine_slice"), file.toString());
        }
    }

    /** yml 에 적힌 darkforest 그림은 모두 있어야 함 */
    @Test
    void runeIconsExist() throws Exception {
        var found = java.util.regex.Pattern.compile("texture: item/([a-z_]+)").matcher(Files.readString(RESOURCES.resolve("runes.yml")));
        while (found.find()) assertTrue(Files.exists(RESOURCES.resolve("textures/item/" + found.group(1) + ".png")), found.group(1));
    }

    /** 한 가지에 집중했을 때 1시간에 강화석 약 50개, 마법가루 약 65개. 채굴과 낚시의 속도는 가정한 값 */
    @Test
    void materialsPerHourMatchTheTarget() {
        var materials = YamlConfiguration.loadConfiguration(RESOURCES.resolve("items.yml").toFile()).getConfigurationSection("materials");
        var stone = materials.getConfigurationSection("mining.drops.enhance-stone");
        double mined = 0;
        for (var ore : java.util.Map.of("IRON", 130, "GOLD", 30, "DIAMOND", 18, "EMERALD", 2).entrySet()) {
            assertEquals(stone.getDouble("chances." + ore.getKey() + "_ORE"), stone.getDouble("chances.DEEPSLATE_" + ore.getKey() + "_ORE"), ore.getKey());
            mined += ore.getValue() * stone.getDouble("chances." + ore.getKey() + "_ORE") / 100 * (stone.getInt("min") + stone.getInt("max")) / 2;
        }
        double stones = mined + 40 / 4 * materials.getInt("crafting.recipes.enhance-stone.amount"); // 철 원석 40개
        assertEquals(50, stones, 3);
        var dust = materials.getConfigurationSection("fishing.drops.enchant-dust");
        double fished = 167 * dust.getDouble("chance") / 100 * (dust.getInt("min") + dust.getInt("max")) / 2; // 한 번에 약 21.5초
        assertEquals(65, fished + 7 * materials.getInt("crafting.recipes.enchant-dust.amount"), 3);
    }

    /** 분해로 나오는 개수: 철 3개당 1개, 다이아몬드 1개당 1개, 네더라이트 주괴 1개당 3개를 더함 */
    @Test
    void dismantleYieldsFollowTheIngredients() {
        var items = YamlConfiguration.loadConfiguration(RESOURCES.resolve("items.yml").toFile()).getConfigurationSection("materials.dismantle.items");
        java.util.Map<String, Integer> used = java.util.Map.of("HELMET", 5, "CHESTPLATE", 8, "LEGGINGS", 7, "BOOTS", 4, "SWORD", 2, "PICKAXE", 3, "AXE", 3, "SHOVEL", 1, "HOE", 2);
        used.forEach((part, count) -> {
            assertEquals(count / 3, items.getInt("IRON_" + part), part);
            assertEquals(count, items.getInt("DIAMOND_" + part), part);
            assertEquals(count + 3, items.getInt("NETHERITE_" + part), part);
            assertFalse(items.contains("GOLDEN_" + part), part);
        });
        for (String name : items.getKeys(false)) assertNotNull(org.bukkit.Material.getMaterial(name), name);
    }

    @Test
    void pluginRunsOnAllPlatformsWithSnowLibrary() {
        YamlConfiguration plugin = YamlConfiguration.loadConfiguration(RESOURCES.resolve("plugin.yml").toFile());
        assertEquals(List.of("SnowLibrary"), plugin.getStringList("depend"));
        assertTrue(plugin.getBoolean("folia-supported"));
        assertFalse(plugin.contains("commands"), "명령어는 SnowLib으로 등록함");
    }

    /** 기본 강화 설정이 꺼져 있고, 켰을 때 그림과 조건이 모두 맞는지 */
    @Test
    void upgradesAreOffByDefaultAndConsistent() {
        YamlConfiguration pylon = YamlConfiguration.loadConfiguration(RESOURCES.resolve("pylon.yml").toFile());
        assertFalse(pylon.getBoolean("pylon.features.upgrade"));
        var tree = pylon.getConfigurationSection("pylon.upgrade.tree");
        java.util.Set<Integer> slots = new java.util.HashSet<>(java.util.Set.of(pylon.getInt("pylon-menu.upgrade.tree.back.slot")));
        for (String mode : List.of("tree", "levels")) for (String id : pylon.getConfigurationSection("pylon.upgrade." + mode).getKeys(false)) {
            var node = pylon.getConfigurationSection("pylon.upgrade." + mode + "." + id);
            if (mode.equals("tree")) assertTrue(slots.add(node.getInt("slot")), id);
            for (String parent : node.getStringList("requires")) assertTrue(tree.contains(parent), id);
            for (String effect : node.getConfigurationSection("effects").getKeys(false)) assertTrue(pylon.contains("pylon-menu.upgrade.effect-names." + effect), effect);
            assertFalse(node.getMapList("cost").isEmpty(), id);
        }
    }
}
