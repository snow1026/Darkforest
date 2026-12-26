package io.github.lumpq.darkforest.core.command;

import io.github.lumpq.darkforest.core.DarkforestImpl;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 설정을 바꾼 뒤 각 기능에 다시 적용하는 동작. /darkforest reload 와 관리자 화면이 함께 사용합니다. */
public final class Reloads {
    private final DarkforestImpl darkforest;
    private final Map<String, Runnable> actions = new LinkedHashMap<>();

    public Reloads(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        // 전체 다시 읽기는 이 순서로 실행. 설정 파일은 먼저 한 번만 읽음
        actions.put("enhance", () -> {
            darkforest.enhanceEngine().reload();
            darkforest.enhance().reloadAll();
            darkforest.reloadStatTicker();
        });
        actions.put("enchant", () -> {
            darkforest.enchantEngine().reload();
            darkforest.enchant().refreshActive();
        });
        // 아이템 정의와 비용은 강화와 인챈트가 함께 읽음
        actions.put("item", () -> {
            actions.get("enhance").run();
            actions.get("enchant").run();
            if (darkforest.materialService() != null) darkforest.materialService().reload();
        });
        actions.put("rune", () -> { if (darkforest.runeService() != null) darkforest.runeService().reload(); });
        actions.put("end", () -> {
            if (darkforest.endAccess() != null) darkforest.endAccess().reload();
            darkforest.startTasks();
        });
        actions.put("auth", () -> { if (darkforest.auth() != null) darkforest.auth().reload(); });
        actions.put("family", () -> {
            if (darkforest.familyService() == null) return;
            darkforest.familyService().load();
            darkforest.familyService().refreshOnlineNames();
            darkforest.familyService().syncDiscordChannels();
        });
        actions.put("game", () -> { }); // 게임 설정은 사용할 때마다 읽으므로 파일만 다시 읽으면 됨
        actions.put("pylon", darkforest::reloadPylonTask);
        actions.put("world", darkforest::reloadWorldSettings);
        actions.put("hours", () -> { if (darkforest.hours() != null) darkforest.hours().reload(); });
        actions.put("backup", () -> { if (darkforest.backups() != null) darkforest.backups().reload(); });
        actions.put("avatar", () -> { if (darkforest.avatarManager() != null) darkforest.avatarManager().reload(); });
        actions.put("gamerule", () -> { if (darkforest.gameRules() != null) darkforest.gameRules().reload(); });
    }

    public List<String> names() { return List.copyOf(actions.keySet()); }

    /** 파일을 다시 읽고 적용. 전역 스레드에서 호출. target이 all이면 전체 */
    public void run(String target) {
        darkforest.reloadManagedConfig();
        actions.forEach((name, action) -> { if (target.equals(name) || target.equals("all") && !name.equals("item")) action.run(); });
        if (target.equals("all") && darkforest.materialService() != null) darkforest.materialService().reload();
    }

    /**
     * 설정 파일의 최상위 항목을 바꿨을 때 다시 적용할 대상
     *
     * @return 파일만 다시 읽으면 되면 game, 자동으로 적용하지 않아야 하면 null
     */
    public static String targetOf(String file, String root) {
        return switch (file) {
            case "enhance.yml", "abilities.yml" -> "enhance";
            case "enchant.yml" -> "enchant";
            case "items.yml" -> "item";
            case "pylon.yml" -> "pylon";
            case "runes.yml" -> "rune";
            case "config.yml" -> switch (root) {
                case "backup" -> "backup";
                case "textures", "debug", "logging", "notice", "update-check", "admin", "hud" -> "game";
                default -> "item";
            };
            case "world.yml" -> switch (root) {
                case "world" -> "world";
                case "gamerules" -> "gamerule";
                case "server-hours" -> "hours";
                case "item-rules" -> "game";
                default -> "end";
            };
            case "players.yml" -> switch (root) {
                case "auth" -> null; // 바꿀 때마다 Discord 봇을 다시 켜지 않도록 함
                case "avatar" -> "avatar";
                default -> "game";
            };
            case "team.yml" -> root.equals("family") ? "family" : "game";
            default -> "all";
        };
    }
}
