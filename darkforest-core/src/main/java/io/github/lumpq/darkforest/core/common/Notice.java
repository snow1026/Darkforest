package io.github.lumpq.darkforest.core.common;

import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.TextUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;

/**
 * 설정에 적은 알림 하나를 보냅니다. 값은 문자열(채팅)이거나 chat, actionbar, title, subtitle, sound, discord를 가진 항목입니다.
 * 비어 있는 부분은 보내지 않습니다.
 */
public final class Notice {
    private final JavaPlugin plugin;
    private final String root;

    /** @param root 설정에서 메시지를 모아 둔 위치 */
    public Notice(JavaPlugin plugin, String root) {
        this.plugin = plugin;
        this.root = root;
    }

    private String part(String key, String part) {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection(root + "." + key);
        String value = section != null ? section.getString(part, "") : part.equals("chat") ? plugin.getConfig().getString(root + "." + key, "") : "";
        return value == null ? "" : value;
    }

    public String text(String key, Var... vars) { return Mini.mm(part(key, "chat"), vars); }

    /** Discord로 보낼 일반 텍스트. 설정하지 않았으면 빈 문자열 */
    public String discord(String key, Var... vars) {
        String template = part(key, "discord");
        return template.isBlank() ? "" : Mini.plain(Mini.mm(template, vars));
    }

    public void send(Collection<? extends Player> players, String key, Var... vars) {
        for (Player player : players) Scheduler.runEntity(plugin, player, () -> send(player, key, vars));
    }

    public void send(CommandSender to, String key, Var... vars) {
        String chat = part(key, "chat");
        if (!chat.isBlank()) TextUtil.send(to, Mini.mm(chat, vars));
        if (!(to instanceof Player player)) return;
        String actionbar = part(key, "actionbar");
        if (!actionbar.isBlank()) TextUtil.actionBar(player, Mini.mm(actionbar, vars));
        String title = part(key, "title");
        String subtitle = part(key, "subtitle");
        if (!title.isBlank() || !subtitle.isBlank()) TextUtil.showTitle(player, Mini.mm(title, vars), Mini.mm(subtitle, vars), 10, 60, 15);
        String sound = part(key, "sound");
        if (!sound.isBlank()) TextUtil.playSound(player, sound, 1f, 1f);
    }
}
