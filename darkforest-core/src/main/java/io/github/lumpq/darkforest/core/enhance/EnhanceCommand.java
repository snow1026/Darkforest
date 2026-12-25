package io.github.lumpq.darkforest.core.enhance;

import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.enhance.lore.LoreParser;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.cost.CostItems;
import io.github.lumpq.darkforest.enhance.Active;
import io.github.lumpq.darkforest.enhance.EnhanceApi;
import io.github.lumpq.darkforest.enhance.EnhanceChance;
import io.github.lumpq.darkforest.enhance.EnhanceSkill;
import io.github.lumpq.darkforest.enhance.EnhanceStat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * /darkforest enhance ... (args 는 "enhance" 뒤부터)
 *   open                                강화 창 열기
 *   give <플레이어> <아이템id> [수량]    costs.yml 의 커스텀 아이템 지급
 *   refresh                             손에 든 아이템의 lore 를 현재 설정으로 갱신
 *   setlevel <단계>                      손에 든 아이템의 강화 단계를 직접 설정 (테스트용)
 *   info                                손에 든 아이템의 강화 정보(적용 중인 능력치/특수 능력) 확인
 */
public class EnhanceCommand {
    private static final List<String> SUBS = List.of("open", "give", "refresh", "setlevel", "info", "settings");
    private static final List<String> AMOUNTS = List.of("1", "16", "64");

    private final EnhanceGui gui;
    private final SettingsCommand settings;
    private final EnhanceEngine enhance;

    public EnhanceCommand(EnhanceGui gui, SettingsCommand settings, EnhanceEngine enhance) {
        this.gui = gui;
        this.settings = settings;
        this.enhance = enhance;
    }

    public void handle(CommandSender sender, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "settings" -> settings.handle(sender, "enhance", Arrays.copyOfRange(args, 1, args.length));
            case "open" -> {
                if (!(sender instanceof Player p)) {
                    TextUtil.send(sender, Component.text("플레이어만 사용할 수 있습니다.", NamedTextColor.RED));
                } else if (!p.hasPermission("darkforest.use")) {
                    TextUtil.send(p, Component.text("권한이 없습니다.", NamedTextColor.RED));
                } else {
                    gui.tryOpen(p);
                }
            }
            case "give" -> {
                if (denied(sender)) return;
                give(sender, label, args);
            }
            case "refresh" -> {
                if (denied(sender)) return;
                Player p = player(sender);
                if (p == null) return;
                ItemStack hand = p.getInventory().getItemInMainHand();
                boolean changed = enhance.refresh(hand);
                if (changed) p.getInventory().setItemInMainHand(hand);
                TextUtil.send(sender, Component.text(changed ? "lore 를 갱신했습니다." : "갱신할 내용이 없습니다.", NamedTextColor.GRAY));
            }
            case "setlevel" -> {
                if (denied(sender)) return;
                Player p = player(sender);
                if (p == null) return;
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (!enhance.isEnhanceable(hand)) {
                    TextUtil.send(sender, Component.text("강화할 수 없는 아이템입니다.", NamedTextColor.RED));
                    return;
                }
                int level;
                try {
                    level = Integer.parseInt(args.length > 1 ? args[1] : "");
                } catch (NumberFormatException e) {
                    TextUtil.send(sender, Component.text(usage(label, "setlevel <단계>"), NamedTextColor.GRAY));
                    return;
                }
                enhance.setLevel(hand, level);
                p.getInventory().setItemInMainHand(hand);
                TextUtil.send(sender, Component.text("강화 단계를 " + enhance.getLevel(hand) + "(으)로 설정했습니다.", NamedTextColor.GREEN));
            }
            case "info" -> {
                if (denied(sender)) return;
                Player p = player(sender);
                if (p != null) info(p);
            }
            default -> TextUtil.send(sender, Component.text(
                    usage(label, "<" + String.join("|", SUBS) + ">"), NamedTextColor.GRAY));
        }
    }

    private void info(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        EnhanceConfig.Rule rule = enhance.ruleOf(hand);
        if (rule == null) {
            TextUtil.send(p, Component.text("강화할 수 없는 아이템입니다.", NamedTextColor.RED));
            return;
        }
        int lv = enhance.getLevel(hand);
        TextUtil.send(p, Component.text("[" + hand.getType() + "] 그룹 " + rule.name() + " · " + lv + "/" + rule.maxLevel() + "강",
                NamedTextColor.YELLOW));

        List<String> stats = new ArrayList<>();
        for (EnhanceStat s : EnhanceApi.get().stats()) {
            Active a = s.active(rule, lv);
            if (a != null) stats.add(s.id() + " = " + LoreParser.number(a.value(), 2, false, false));
        }
        List<String> skills = new ArrayList<>();
        for (EnhanceSkill s : EnhanceApi.get().skills()) {
            if (s.active(rule, lv) != null) skills.add(s.id());
        }
        TextUtil.send(p, Component.text("능력치: " + (stats.isEmpty() ? "-" : String.join(", ", stats)), NamedTextColor.GRAY));
        TextUtil.send(p, Component.text("특수 능력: " + (skills.isEmpty() ? "-" : String.join(", ", skills)), NamedTextColor.GRAY));

        if (lv < rule.maxLevel()) {
            EnhanceChance c = enhance.chance(rule, lv + 1);
            TextUtil.send(p, Component.text(String.format(Locale.ROOT, "다음 강화(%d강): 성공 %s%% / 실패 %s%% / 하락 %s%% / 파괴 %s%%",
                            lv + 1, LoreParser.number(c.success(), 2, false, false), LoreParser.number(c.fail(), 2, false, false),
                            LoreParser.number(c.down(), 2, false, false), LoreParser.number(c.destroy(), 2, false, false)),
                    NamedTextColor.GRAY));
        }
    }

    private void give(CommandSender sender, String label, String[] args) {
        if (args.length < 3) {
            TextUtil.send(sender, Component.text(usage(label, "give <플레이어> <아이템id> [수량]"), NamedTextColor.GRAY));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            TextUtil.send(sender, Component.text("플레이어를 찾을 수 없습니다: " + args[1], NamedTextColor.RED));
            return;
        }
        CostItems.Def def = enhance.costs().items().get(args[2]);
        if (def == null) {
            TextUtil.send(sender, Component.text("정의되지 않은 커스텀 아이템: " + args[2], NamedTextColor.RED));
            return;
        }
        int amount;
        try {
            amount = args.length > 3 ? Math.max(1, Integer.parseInt(args[3])) : 1;
        } catch (NumberFormatException e) {
            amount = 1;
        }
        enhance.costs().items().give(target, def, amount);
        TextUtil.send(sender, Component.text(target.getName() + " 에게 " + def.id() + " x" + amount + " 지급", NamedTextColor.GREEN));
    }

    /** 권한이 없으면 메시지를 보내고 true */
    private boolean denied(CommandSender sender) {
        if (sender.hasPermission("darkforest.admin")) return false;
        TextUtil.send(sender, Component.text("권한이 없습니다.", NamedTextColor.RED));
        return true;
    }

    private Player player(CommandSender sender) {
        if (sender instanceof Player p) return p;
        TextUtil.send(sender, Component.text("플레이어만 사용할 수 있습니다.", NamedTextColor.RED));
        return null;
    }

    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[0].equalsIgnoreCase("settings")) {
            return settings.complete(sender, "enhance", Arrays.copyOfRange(args, 1, args.length));
        }
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : SUBS) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            for (String playerName : Scheduler.onlinePlayerNames()) {
                if (playerName.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(playerName);
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            for (String id : enhance.costs().items().ids()) {
                if (id.toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT))) out.add(id);
            }
        } else if (args.length == 4 && args[0].equalsIgnoreCase("give")) {
            for (String amount : AMOUNTS) if (amount.startsWith(args[3])) out.add(amount);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("setlevel") && sender instanceof Player p) {
            EnhanceConfig.Rule rule = enhance.ruleOf(p.getInventory().getItemInMainHand());
            int max = rule != null ? rule.maxLevel() : enhance.config().maxLevel();
            for (int i = 0; i <= max; i++) {
                String s = String.valueOf(i);
                if (s.startsWith(args[1])) out.add(s);
            }
        }
        return out;
    }

    private static String usage(String label, String arguments) {
        String prefix = label.equalsIgnoreCase("darkforest") || label.equalsIgnoreCase("df")
                ? "/" + label + " enhance" : "/" + label;
        return "사용법: " + prefix + " " + arguments;
    }
}
