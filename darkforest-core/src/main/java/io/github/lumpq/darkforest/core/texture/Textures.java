package io.github.lumpq.darkforest.core.texture;

import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.pack.FontTexture;
import io.github.lumpq.snowlib.pack.GuiTexture;
import io.github.lumpq.snowlib.pack.ItemTexture;
import io.github.lumpq.snowlib.pack.PluginPack;
import io.github.lumpq.snowlib.pack.TextureSource;
import io.github.lumpq.snowlib.pack.VanillaTexture;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Darkforest의 텍스처를 SnowLib 서버 리소스팩에 등록합니다. 팩 빌드와 배포는 SnowLibrary가 맡습니다.
 *
 * <p>ID는 {@code darkforest:gui/<이름>}과 {@code darkforest:item/<이름>}입니다. 서버 관리자가
 * {@code plugins/Darkforest/pack}에 SnowLibrary와 같은 구조로 넣은 파일도 함께 등록합니다.
 */
@SuppressWarnings("unused")
public final class Textures implements Listener {
    /** 창 줄 수에 맞춰 그린 이미지라 줄 수가 다르면 사용하지 않음 */
    private static final List<String> GUIS = List.of("enhance", "enchant", "dismantle", "lock_2", "lock_3", "lock_4", "lock_5", "lock_6",
            "pylon_recruit", "pylon_revive", "pylon_gift", "pylon_list");
    /**
     * 줄 수나 버튼에 맞춰 고르는 배경과 그 줄 수. 창 제목에 넣을 글자 이미지로 등록하며, 버튼 테두리는 {@link #FRAMES}를
     * 필요한 칸에만 겹쳐 그립니다.
     */
    private static final Map<String, Integer> BOARDS = boards();
    private static final List<String> FRAMES = List.of("button", "gold", "locked", "rune");
    /** 트리의 연결선. 칸 가운데에서 한쪽 끝까지의 9픽셀짜리 조각이며 방향은 북, 동, 남, 서 순서 */
    private static final List<String> LINKS = List.of("off", "on");
    private static final int LINK_LIT = 16;
    /** 테두리 이미지의 크기와, 칸 바깥으로 나온 두께 */
    private static final int FRAME_SIZE = 20;
    private static final int FRAME_BORDER = 1;
    /** 창 제목의 글자 기준선은 창 위에서 13픽셀, 첫 글자는 왼쪽에서 8픽셀 */
    private static final int TITLE_Y = 13;
    private static final int TITLE_X = 8;
    private static final int WIDTH = 176;
    /** 모서리 장식이 창 밖으로 나오도록 이미지 둘레에 둔 여백 */
    private static final int MARGIN = 12;
    private static final List<String> BASE_ITEMS = List.of("enhance_stone", "enchant_dust", "protect_stone", "magic_shard", "magic_piece",
            "button_enhance", "button_enhance_off", "button_max", "button_info", "button_dismantle", "button_dismantle_off", "result_hint", "button_roll", "button_roll_off",
            "button_lock", "button_lock_off", "button_back", "slot_hint",
            "tome_free", "tome_locked", "tome_unlockable", "tome_cursed", "tome_limit",
            "pylon_recruit", "pylon_revive", "pylon_shop", "pylon_scout", "pylon_gift", "pylon_storage", "pylon_draw",
            "pylon_members", "pylon_log", "pylon_alerts", "pylon_redeem", "pylon_upgrade", "pylon_locked", "pylon_step_on", "pylon_step_off",
            "admin_settings", "admin_family", "admin_death", "admin_game", "admin_hours", "admin_backup", "admin_reload", "admin_info", "admin_add",
            "admin_back", "admin_previous", "admin_next", "admin_yes", "admin_no", "admin_on", "admin_off", "admin_number", "admin_text", "admin_list", "admin_folder",
            "admin_teleport", "admin_win", "admin_players", "admin_log", "admin_pause", "admin_maintenance", "pylon_stand", "button_fuse", "button_fuse_off");
    /** 룬의 속성과 그 등급. 등급마다의 룬 그림과 검격 그림 6장이 있음 */
    private static final Map<String, List<String>> RUNES = runes();
    /** 룬 기술의 그림. 이름마다 6장 */
    private static final List<String> EFFECTS = List.of("flame", "frost", "thunder", "bolt", "poison", "gust", "steel", "earth", "quake", "splash", "wave", "blood", "mark", "orb", "tentacle",
            "flash", "halo", "pillar", "beam", "shade", "wisp", "souls", "vortex", "crush",
            "cut_wind", "cut_void", "void", "rift", "creation", "blade", "genesis",
            "cut_space", "space", "seam", "gate", "ruin", "crater", "doom", "banner", "feeler", "devour", "maw", "clock", "dial", "chaos", "charm", "mad", "fate", "dice", "order", "judge", "court", "life", "spirit", "leaf", "tree", "meadow", "wither");
    /** HUD와 머리 위에 보이는 상태 */
    private static final List<String> STATUSES = List.of("combat", "burn", "chill", "freeze", "venom", "crack", "root", "soaked", "marked", "lit", "weight", "wind", "rush", "guard", "stance", "regen", "focus", "veil", "souls", "hollow", "primed", "blades", "realm",
            "shattered", "sapped", "weakened", "stasis", "warped", "charmed", "unlucky", "sealed", "gate", "war", "avatar", "feast", "law", "spirit");
    /** HUD에 아이콘이 있는 바닐라 효과 */
    public static final List<String> POTIONS = List.of("speed", "slowness", "haste", "mining_fatigue", "strength", "weakness", "regeneration", "poison", "wither", "resistance", "fire_resistance", "blindness", "darkness",
            "glowing", "levitation", "absorption", "invisibility", "jump_boost", "slow_falling", "hunger", "night_vision", "water_breathing");
    private static final List<String> GRADES = List.of("common", "rare", "epic", "legendary", "mythic", "genesis");
    private static final List<String> ITEMS = items();

    private final JavaPlugin plugin;
    private final Set<UUID> loaded = ConcurrentHashMap.newKeySet();
    private boolean hearts;

    /** 룬 그림까지 더한 아이템 텍스처 */
    private static List<String> items() {
        List<String> out = new ArrayList<>(BASE_ITEMS);
        out.add("rune_empty");
        RUNES.forEach((element, grades) -> {
            for (String grade : grades) out.add("rune_" + element + "_" + grade);
            for (int frame = 0; frame < 6; frame++) out.add("fx_slash_" + element + "_" + frame);
            for (int frame = 0; frame < 6; frame++) out.add("fx_trail_" + element + "_" + frame);
        });
        for (String status : STATUSES) if (!status.equals("combat")) out.add("status_" + status);
        for (int digit = 0; digit < 10; digit++) out.add("status_num_" + digit);
        for (String effect : EFFECTS) for (int frame = 0; frame < 6; frame++) out.add("fx_" + effect + "_" + frame);
        return List.copyOf(out);
    }

    private static Map<String, List<String>> runes() {
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (String basic : List.of("flame", "frost", "thunder", "poison", "wind", "steel", "earth", "water")) out.put(basic, List.of("common", "rare", "epic", "legendary"));
        for (String rare : List.of("blood", "light", "dark", "soul", "gravity")) out.put(rare, List.of("rare", "epic", "legendary", "mythic"));
        for (String epic : List.of("void", "creation", "space", "destruction", "war", "devour", "time", "chaos", "fate", "order", "life")) out.put(epic, List.of("epic", "legendary", "mythic", "genesis"));
        return out;
    }

    /** 룬 등급의 색으로 테두리를 그린 설명창의 스타일 ID */
    public static String tooltip(String grade) { return "minecraft:darkforest_rune_" + grade; }

    private static Map<String, Integer> boards() {
        Map<String, Integer> boards = new LinkedHashMap<>();
        // 차례로 바꿔 움직이는 룬 강화 창: 평소, 힘이 모일 때, 실패했을 때, 오른 등급마다 빛날 때
        for (String phase : List.of("", "_charge", "_fail", "_rare", "_epic", "_legendary", "_mythic", "_genesis")) for (int frame = 0; frame < 8; frame++) boards.put("rune_altar" + phase + frame + "_5", 5);
        for (int frame = 0; frame < 8; frame++) boards.put("rune_engrave" + frame + "_5", 5);
        boards.put("pylon_menu_4", 4);
        boards.put("pylon_tree_6", 6);
        boards.put("pylon_level_3", 3);
        for (int rows = 1; rows <= 6; rows++) boards.put("pylon_storage_" + rows, rows);
        for (int rows = 1; rows <= 5; rows++) boards.put("pylon_storage_nav_" + rows, rows + 1); // 마지막 줄은 페이지 이동
        boards.put("pylon_shop_3", 3);
        boards.put("pylon_alerts_3", 3);
        boards.put("avatar_5", 5);
        boards.put("admin_main_5", 5);
        boards.put("admin_list_6", 6);
        boards.put("admin_confirm_3", 3);
        return Collections.unmodifiableMap(boards);
    }

    public Textures(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /** SnowLibrary의 첫 빌드에 포함되도록 플러그인이 켜질 때 호출 */
    public void register() {
        for (String name : GUIS) {
            GuiTexture.builder(plugin, "gui/" + name).source(TextureSource.resource(plugin, "textures/gui/" + name + ".png")).offset(-MARGIN, -MARGIN).build();
        }
        for (String name : ITEMS) {
            ItemTexture.builder(plugin, "item/" + name).source(TextureSource.resource(plugin, "textures/item/" + name + ".png")).build();
        }
        // 설명창 그림은 SnowLib에 전용 타입이 없어 바닐라에 없는 이름으로 넣음. 늘어나는 방식은 옆의 .mcmeta 를 따름
        for (String grade : GRADES) for (String part : List.of("background", "frame")) {
            VanillaTexture.replace(plugin, "gui/sprites/tooltip/darkforest_rune_" + grade + "_" + part, TextureSource.resource(plugin, "textures/tooltip/rune_" + grade + "_" + part + ".png"));
        }
        BOARDS.forEach((name, rows) -> FontTexture.from(plugin, "gui/" + name, TextureSource.resource(plugin, "textures/gui/" + name + ".png"),
                114 + rows * 18 + MARGIN * 2, TITLE_Y + MARGIN));
        ItemTexture.builder(plugin, "model/ice_shard").source(TextureSource.resource(plugin, "textures/model/ice_shard.json")).build();
        registerHud();
        for (String frame : FRAMES) for (int row = 0; row < 6; row++) {
            FontTexture.from(plugin, frame(frame, row), TextureSource.resource(plugin, "textures/gui/frame_" + frame + ".png"), FRAME_SIZE, TITLE_Y - (17 + 18 * row - FRAME_BORDER));
        }
        for (String state : LINKS) for (int row = 0; row < 6; row++) for (int side = 0; side < 4; side++) {
            boolean vertical = side % 2 == 0;
            int top = 17 + 18 * row + (vertical ? (side == 0 ? 0 : 9) : 7);
            FontTexture.from(plugin, link(state, row, side), TextureSource.resource(plugin, "textures/gui/link_" + state + (vertical ? "_v" : "_h") + ".png"), vertical ? 9 : 4, TITLE_Y - top);
        }
        try {
            Files.createDirectories(plugin.getDataFolder().toPath().resolve("pack"));
            PluginPack.builder(plugin).components("pack").register();
        } catch (IOException e) {
            plugin.getLogger().warning("pack 폴더를 만들지 못했습니다: " + e.getMessage());
        }
    }

    /** 액션바 글자의 위쪽 끝은 화면 아래에서 72픽셀. ascent 를 줄인 만큼 아래로 내려감 */
    private static int below(int bottom) { return bottom - 65; }

    private void hud(String name, int height, int bottom) { FontTexture.from(plugin, "hud/" + name, TextureSource.resource(plugin, "textures/hud/" + name.substring(4) + ".png"), height, below(bottom)); }

    private void registerHud() {
        hud("hud_bar", 9, 39);
        for (int size = 1; size <= 64; size *= 2) {
            hud("hud_fill_" + size, 7, 38);
            hud("hud_line_" + size, 2, 33);
        }
        for (int digit = 0; digit < 10; digit++) {
            hud("hud_num_" + digit, 7, 38);
            hud("hud_tiny_" + digit, 5, 32);
        }
        for (String sign : List.of("heart", "slash", "dot")) hud("hud_num_" + sign, 7, 38);
        for (String status : STATUSES) hud("hud_status_" + status, 11, 38);
        for (String potion : POTIONS) hud("hud_status_potion_" + potion, 11, 38);
        hearts = plugin.getConfig().getBoolean("textures.enabled", true) && plugin.getConfig().getBoolean("hud.enabled", true) && plugin.getConfig().getBoolean("hud.health.enabled", true);
        if (!hearts) return;
        // 한 줄 체력이 대신하므로 원래 하트를 투명하게 함. 탈것의 하트는 그대로
        List<String> names = new ArrayList<>(List.of("container", "container_blinking", "container_hardcore", "container_hardcore_blinking"));
        for (String kind : List.of("", "absorbing_", "frozen_", "poisoned_", "withered_")) for (String mode : List.of("", "hardcore_")) for (String size : List.of("full", "half")) for (String blink : List.of("", "_blinking")) names.add(kind + mode + size + blink);
        for (String name : names) VanillaTexture.replace(plugin, "gui/sprites/hud/heart/" + name, TextureSource.resource(plugin, "textures/hud/empty.png"));
    }

    /** 원래 하트를 지우고 한 줄 체력으로 보여 주는지. 서버를 켤 때 정해짐 */
    public boolean hearts() { return hearts; }

    public int count() { return GUIS.size() + ITEMS.size() + BOARDS.size() + FRAMES.size() + LINKS.size(); }

    public Collection<String> itemNames() { return ITEMS; }

    /** 서버 팩이 꺼져 있으면 텍스처를 쓰는 아이템과 창을 만들지 않음 */
    public boolean enabled() {
        return Snow.get().pack().enabled() && plugin.getConfig().getBoolean("textures.enabled", true);
    }

    /** 팩을 적용한 플레이어인지. 적용하지 않은 플레이어에게는 바닐라 아이템으로 그린 창을 보여 줌 */
    public boolean visibleTo(Player player) {
        return enabled() && loaded.contains(player.getUniqueId());
    }

    /** namespace를 생략하면 Darkforest의 텍스처 */
    public static String id(String name) {
        String value = name.trim().toLowerCase(Locale.ROOT);
        return value.contains(":") ? value : "darkforest:" + value;
    }

    /** 플레이어에게 보여 줄 창 배경. 사용할 수 없으면 null */
    public GuiTexture gui(Player player, String name) {
        return visibleTo(player) ? GuiTexture.fromId(id(name)) : null;
    }

    /**
     * 전용 배경 위에 쓸 창 제목. 배경 색에 묻히지 않도록 config.yml 의 textures.title-color 로 칠함.
     * 색을 비워 두었거나 직접 만든 배경이면 yml에 적은 색 그대로
     */
    public String heading(String design, String title) {
        String color = plugin.getConfig().getString("textures.title-color", "#2e1e0c").trim();
        String id = id(design);
        boolean own = id.startsWith("darkforest:gui/") && (GUIS.contains(id.substring("darkforest:gui/".length())) || BOARDS.containsKey(id.substring("darkforest:gui/".length())));
        if (!own || title.isEmpty() || !color.matches("#[0-9a-fA-F]{6}|[a-z_]+")) return title;
        return "<" + color + ">" + Mini.escape(Mini.plain(title));
    }

    private static String frame(String style, int row) { return "gui/frame_" + style + "_" + row; }
    private static String link(String state, int row, int side) { return "gui/link_" + state + "_" + row + "_" + side; }

    /**
     * 배경과 버튼 테두리를 포함한 창 제목(MiniMessage). 그린 뒤 글자 위치로 돌아오므로 제목은 밀리지 않음
     *
     * @param design 줄 수를 뺀 배경 이름. 예) gui/pylon_menu
     * @param rows 배경 이름 뒤에 붙는 줄 수
     * @param slots 테두리를 그릴 칸
     * @param style 테두리 종류: button, gold, locked, rune
     * @return 그 줄 수의 배경이 없거나 플레이어가 팩을 적용하지 않았으면 null
     */
    public String title(Player player, String design, int rows, Collection<Integer> slots, String style, String title) {
        Map<Integer, String> frames = new LinkedHashMap<>();
        for (int slot : slots) frames.put(slot, style);
        return title(player, design, rows, frames, Map.of(), title);
    }

    /**
     * 칸마다 테두리 종류가 다르거나 칸 사이를 선으로 잇는 창의 제목
     *
     * @param frames 칸 → 테두리 종류
     * @param links 칸 → 선이 뻗는 방향의 합. 북 1, 동 2, 남 4, 서 8, 켜진 선이면 16을 더함
     */
    public String title(Player player, String design, int rows, Map<Integer, String> frames, Map<Integer, Integer> links, String title) {
        String name = design.substring(design.lastIndexOf('/') + 1) + "_" + rows;
        if (!visibleTo(player) || !id(design).startsWith("darkforest:gui/") || !BOARDS.containsKey(name)) return null;
        String board = glyph("gui/" + name);
        if (board.isEmpty()) return null; // 아직 팩을 만들지 않음
        // 글자 이미지는 폭보다 1픽셀 더 나아감
        StringBuilder out = new StringBuilder(shift(-TITLE_X - MARGIN)).append(board).append(shift(TITLE_X + MARGIN - (WIDTH + MARGIN * 2 + 1)));
        links.forEach((slot, mask) -> {
            if (slot < 0 || slot >= rows * 9) return;
            for (int side = 0; side < 4; side++) if ((mask & 1 << side) != 0) {
                boolean vertical = side % 2 == 0;
                int x = 7 + 18 * (slot % 9) - TITLE_X + (vertical ? 7 : side == 1 ? 9 : 0);
                out.append(shift(x)).append(glyph(link((mask & LINK_LIT) != 0 ? "on" : "off", slot / 9, side))).append(shift(-x - (vertical ? 4 : 9) - 1));
            }
        });
        frames.forEach((slot, style) -> {
            if (slot < 0 || slot >= rows * 9) return;
            int x = 7 + 18 * (slot % 9) - FRAME_BORDER - TITLE_X;
            out.append(shift(x)).append(glyph(frame(style, slot / 9))).append(shift(-x - FRAME_SIZE - 1));
        });
        return out.append(heading("gui/" + name, title)).toString();
    }

    /** 색을 입히지 않은 글자 이미지. 아직 팩에 없으면 빈 문자열 */
    public static String raw(String name) { return FontTexture.fromId("darkforest:" + name).text(); }

    private static String glyph(String name) {
        String text = raw(name);
        return text.isEmpty() ? "" : "<white>" + text + "</white>";
    }

    public static String shift(int pixels) { return pixels == 0 ? "" : "<shift:" + pixels + ">"; }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> loaded.add(event.getPlayer().getUniqueId());
            case DECLINED, FAILED_DOWNLOAD, FAILED_RELOAD, DISCARDED, INVALID_URL -> loaded.remove(event.getPlayer().getUniqueId());
            default -> { } // 받는 중
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { loaded.remove(event.getPlayer().getUniqueId()); }
}
