package io.github.lumpq.darkforest.core.util;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Names;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

/** 플레이어에게 텍스트와 소리를 보냅니다. 문자열은 모두 MiniMessage입니다. */
public final class TextUtil {
    private TextUtil() {}

    public static void send(CommandSender sender, String mini) { SnowText.of(mini).send(sender); }

    /** HUD를 보는 사람에게는 HUD와 겹치지 않게 함께 그림 */
    public static void actionBar(Player player, String mini) {
        if (DarkforestImpl.get().hud() == null || !DarkforestImpl.get().hud().message(player, mini)) SnowText.of(mini).actionBar(player);
    }

    public static void showTitle(Player player, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        SnowText.of(title).title(player, SnowText.of(subtitle), fadeIn, stay, fadeOut);
    }

    public static void broadcast(Plugin owner, String mini) {
        Scheduler.runGlobal(owner, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) Scheduler.runEntity(owner, player, () -> send(player, mini));
        });
    }

    public static void playSound(Player player, String sound, float volume, float pitch) {
        player.playSound(player.getLocation(), sound, SoundCategory.MASTER, volume, pitch);
    }

    public static void broadcastSound(Plugin owner, String sound, float volume, float pitch) {
        Scheduler.runGlobal(owner, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                Scheduler.runEntity(owner, player, () -> playSound(player, sound, volume, pitch));
            }
        });
    }

    /** 표시되는 아이템 이름. 플레이어가 지은 이름의 치환자는 실행되지 않음 */
    public static String effectiveName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        String custom = meta == null ? null : DarkforestImpl.get().platform().customName(meta);
        return custom != null ? Mini.guard(custom) : Names.material(item.getType());
    }
}
