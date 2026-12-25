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
import java.util.function.BinaryOperator;

/**
 * 설정에 적은 알림 하나를 보냅니다. 값은 문자열(채팅)이거나 chat, actionbar, title, subtitle, sound, discord를 가진 항목입니다.
 * 비어 있는 부분은 보내지 않습니다.
 */
public final class Notice {
    private final JavaPlugin plugin;
    private final String root;
    private final BinaryOperator<String> filter;

    /** @param root 설정에서 메시지를 모아 둔 위치 */
    public Notice(JavaPlugin plugin, String root) { this(plugin, root, (part, template) -> template); }

    /** @param filter 보내기 전에 문구를 고침. 항목 이름(chat, discord 등)과 문구를 받음 */
    public Notice(JavaPlugin plugin, String root, BinaryOperator<String> filter) {
        this.plugin = plugin;
        this.root = root;
        this.filter = filter;
    }

    private String part(String key, String part) {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection(root + "." + key);
        String value = section != null ? section.getString(part, "") : part.equals("chat") ? plugin.getConfig().getString(root + "." + key, "") : "";
        return value == null || value.isEmpty() ? "" : filter.apply(part, value);
    }

    public String text(String key, Var... vars) { return Mini.mm(part(key, "chat"), vars); }

    /** Discord로 보낼 일반 텍스트. 설정하지 않았으면 빈 문자열 */
    public String discord(String key, Var... vars) {
        String template = part(key, "discord");
        return template.isBlank() || !uses("discord") ? "" : Mini.plain(Mini.mm(template, vars));
    }

    public void send(Collection<? extends Player> players, String key, Var... vars) {
        for (Player player : players) Scheduler.runEntity(plugin, player, () -> send(player, key, vars));
    }

    private boolean uses(String way) { return plugin.getConfig().getBoolean("notice." + way, way.equals("chat") || way.equals("sound") || way.equals("discord")); }

    /** 액션바로 보내는지. 매초 바뀌는 안내를 채팅으로 도배하지 않도록 확인할 때 사용 */
    public boolean actionbar() { return uses("actionbar"); }

    /** 꺼진 방식으로만 적힌 알림은 놓치지 않도록 채팅으로 대신 보냄 */
    public void send(CommandSender to, String key, Var... vars) {
        String chat = part(key, "chat");
        String actionbar = part(key, "actionbar");
        String title = part(key, "title");
        String subtitle = part(key, "subtitle");
        boolean player = to instanceof Player;
        boolean bar = player && uses("actionbar") && !actionbar.isBlank();
        boolean big = player && uses("title") && !(title.isBlank() && subtitle.isBlank());
        if (uses("chat")) {
            if (!chat.isBlank()) TextUtil.send(to, Mini.mm(chat, vars));
            else if (!bar && !big) {
                String text = !actionbar.isBlank() ? actionbar : title.isBlank() || subtitle.isBlank() ? title + subtitle : title + " " + subtitle;
                if (!text.isBlank()) TextUtil.send(to, Mini.mm(text, vars));
            }
        }
        if (!player) return;
        Player viewer = (Player) to;
        if (bar) TextUtil.actionBar(viewer, Mini.mm(actionbar, vars));
        if (big) TextUtil.showTitle(viewer, Mini.mm(title, vars), Mini.mm(subtitle, vars), 10, 60, 15);
        String sound = part(key, "sound");
        if (uses("sound") && !sound.isBlank()) TextUtil.playSound(viewer, sound, 1f, 1f);
    }
}
