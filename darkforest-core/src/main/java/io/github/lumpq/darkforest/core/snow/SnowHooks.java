package io.github.lumpq.darkforest.core.snow;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.end.EndState;
import io.github.lumpq.darkforest.family.Family;
import io.github.lumpq.darkforest.rune.Rune;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * SnowLib을 쓰는 다른 플러그인과 GUI 설정에서 Darkforest를 사용할 수 있게 placeholder와 action을 등록합니다.
 * 등록한 항목은 플러그인이 꺼질 때 SnowLib이 정리합니다.
 */
public final class SnowHooks {
    private SnowHooks() {}

    public static void register(DarkforestImpl darkforest) {
        Plugin plugin = darkforest.plugin();
        SnowRegistry.registerPlaceholder(plugin, "darkforest_level", (sender, args) -> sender instanceof Player player
                ? String.valueOf(darkforest.enhance().level(player.getInventory().getItemInMainHand())) : "0");
        SnowRegistry.registerPlaceholder(plugin, "darkforest_family", (sender, args) -> sender instanceof Player player
                ? darkforest.families().of(player).map(Family::name).orElse("") : "");
        SnowRegistry.registerPlaceholder(plugin, "darkforest_end", (sender, args) ->
                darkforest.end().state() == EndState.OPEN ? "열림" : "닫힘");
        SnowRegistry.actions().register(plugin, "darkforest_enhance", (context, args) -> darkforest.enhance().open(context.player()));
        SnowRegistry.actions().register(plugin, "darkforest_enchant", (context, args) -> darkforest.enchant().open(context.player()));
        SnowRegistry.registerPlaceholder(plugin, "darkforest_rune", (sender, args) -> {
            Rune rune = sender instanceof Player player ? darkforest.runes().engraved(player.getInventory().getItemInMainHand()) : null;
            return rune == null ? "" : darkforest.runes().element(rune.element()).name();
        });
        SnowRegistry.actions().register(plugin, "darkforest_rune_upgrade", (context, args) -> darkforest.runes().openUpgrade(context.player()));
        SnowRegistry.actions().register(plugin, "darkforest_rune_engrave", (context, args) -> darkforest.runes().openEngrave(context.player()));
        SnowRegistry.actions().register(plugin, "darkforest_dismantle", (context, args) -> darkforest.materials().openDismantle(context.player()));
    }
}
