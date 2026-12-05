package io.github.lumpq.darkforest.force;

import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.ForceApi;
import io.github.lumpq.darkforest.force.api.ForceSkill;
import io.github.lumpq.darkforest.force.api.ForceStat;
import io.github.lumpq.darkforest.force.cost.CustomItems;
import io.github.lumpq.darkforest.force.lore.LoreParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /darkforest reload                              설정 전부 다시 읽기
 * /darkforest open                                강화 창 열기
 * /darkforest give <플레이어> <아이템id> [수량]    costs.yml 의 커스텀 아이템 지급
 * /darkforest refresh                             손에 든 아이템의 lore 를 현재 설정으로 갱신
 * /darkforest setlevel <단계>                      손에 든 아이템의 강화 단계를 직접 설정 (테스트용)
 * /darkforest info                                손에 든 아이템의 강화 정보(적용 중인 능력치/특수 능력) 확인
 */
public final class ForceCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of("open", "reload", "give", "refresh", "setlevel", "info");

    private final Plugin plugin;
    private final ForceGui gui;

    public ForceCommand(Plugin plugin, ForceGui gui) {
        this.plugin = plugin;
        this.gui = gui;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String @NonNull [] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "reload" -> {
                if (admin(sender)) return true;
                try {
                    plugin.reloadConfig();   // config.yml (registry)
                    Force.reload();          // force/force.yml, force/items.yml
                    ForceApi.reloadAll();    // force/details/*, force/details/skills/*, force/costs.yml
                    sender.sendMessage(Component.text("설정을 다시 불러왔습니다.", NamedTextColor.GREEN));
                } catch (Exception e) {
                    sender.sendMessage(Component.text("설정 로드 실패: " + e.getMessage(), NamedTextColor.RED));
                }
            }
            case "open" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage(Component.text("플레이어만 사용할 수 있습니다.", NamedTextColor.RED));
                } else if (!p.hasPermission("darkforest.use")) {
                    p.sendMessage(Component.text("권한이 없습니다.", NamedTextColor.RED));
                } else {
                    gui.tryOpen(p);
                }
            }
            case "give" -> {
                if (admin(sender)) return true;
                give(sender, args);
            }
            case "refresh" -> {
                if (admin(sender)) return true;
                Player p = player(sender);
                if (p == null) return true;
                ItemStack hand = p.getInventory().getItemInMainHand();
                boolean changed = Force.refresh(hand);
                if (changed) p.getInventory().setItemInMainHand(hand);
                sender.sendMessage(Component.text(changed ? "lore 를 갱신했습니다." : "갱신할 내용이 없습니다.", NamedTextColor.GRAY));
            }
            case "setlevel" -> {
                if (admin(sender)) return true;
                Player p = player(sender);
                if (p == null) return true;
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (!Force.isEnhanceable(hand)) {
                    sender.sendMessage(Component.text("강화할 수 없는 아이템입니다.", NamedTextColor.RED));
                    return true;
                }
                int level;
                try {
                    level = Integer.parseInt(args.length > 1 ? args[1] : "");
                } catch (NumberFormatException e) {
                    sender.sendMessage(Component.text("사용법: /" + label + " setlevel <단계>", NamedTextColor.GRAY));
                    return true;
                }
                Force.setLevel(hand, level);
                p.getInventory().setItemInMainHand(hand);
                sender.sendMessage(Component.text("강화 단계를 " + Force.getLevel(hand) + "(으)로 설정했습니다.", NamedTextColor.GREEN));
            }
            case "info" -> {
                if (admin(sender)) return true;
                Player p = player(sender);
                if (p != null) info(p);
            }
            default -> sender.sendMessage(Component.text(
                    "사용법: /" + label + " <" + String.join("|", SUBS) + ">", NamedTextColor.GRAY));
        }
        return true;
    }

    private void info(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        ForceConfig.Rule rule = Force.ruleOf(hand);
        if (rule == null) {
            p.sendMessage(Component.text("강화할 수 없는 아이템입니다.", NamedTextColor.RED));
            return;
        }
        int lv = Force.getLevel(hand);
        p.sendMessage(Component.text("[" + hand.getType() + "] 그룹 " + rule.name() + " · " + lv + "/" + rule.maxLevel() + "강",
                NamedTextColor.YELLOW));

        List<String> stats = new ArrayList<>();
        for (ForceStat s : ForceApi.stats()) {
            Active a = s.active(rule, lv);
            if (a != null) stats.add(s.id() + " = " + LoreParser.number(a.value(), 2, false, false));
        }
        List<String> skills = new ArrayList<>();
        for (ForceSkill s : ForceApi.skills()) {
            if (s.active(rule, lv) != null) skills.add(s.id());
        }
        p.sendMessage(Component.text("능력치: " + (stats.isEmpty() ? "-" : String.join(", ", stats)), NamedTextColor.GRAY));
        p.sendMessage(Component.text("특수 능력: " + (skills.isEmpty() ? "-" : String.join(", ", skills)), NamedTextColor.GRAY));

        if (lv < rule.maxLevel()) {
            ForceConfig.Chance c = Force.chance(rule, lv + 1);
            p.sendMessage(Component.text(String.format(Locale.ROOT, "다음 강화(%d강): 성공 %s%% / 실패 %s%% / 하락 %s%% / 파괴 %s%%",
                    lv + 1, LoreParser.number(c.success(), 2, false, false), LoreParser.number(c.fail(), 2, false, false),
                    LoreParser.number(c.down(), 2, false, false), LoreParser.number(c.destroy(), 2, false, false)),
                    NamedTextColor.GRAY));
        }
    }

    private void give(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Component.text("사용법: /darkforest give <플레이어> <아이템id> [수량]", NamedTextColor.GRAY));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(Component.text("플레이어를 찾을 수 없습니다: " + args[1], NamedTextColor.RED));
            return;
        }
        CustomItems.Def def = Force.costs().items().get(args[2]);
        if (def == null) {
            sender.sendMessage(Component.text("정의되지 않은 커스텀 아이템: " + args[2], NamedTextColor.RED));
            return;
        }
        int amount;
        try {
            amount = args.length > 3 ? Math.max(1, Integer.parseInt(args[3])) : 1;
        } catch (NumberFormatException e) {
            amount = 1;
        }
        CustomItems.give(target, def, amount);
        sender.sendMessage(Component.text(target.getName() + " 에게 " + def.id() + " x" + amount + " 지급", NamedTextColor.GREEN));
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission("darkforest.admin")) return false;
        sender.sendMessage(Component.text("권한이 없습니다.", NamedTextColor.RED));
        return true;
    }

    private Player player(CommandSender sender) {
        if (sender instanceof Player p) return p;
        sender.sendMessage(Component.text("플레이어만 사용할 수 있습니다.", NamedTextColor.RED));
        return null;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String alias, @NotNull String @NonNull [] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : SUBS) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(p.getName());
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            for (String id : Force.costs().items().ids()) {
                if (id.startsWith(args[2])) out.add(id);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("setlevel") && sender instanceof Player p) {
            ForceConfig.Rule rule = Force.ruleOf(p.getInventory().getItemInMainHand());
            int max = rule != null ? rule.maxLevel() : Force.config().maxLevel();
            for (int i = 0; i <= max; i++) {
                String s = String.valueOf(i);
                if (s.startsWith(args[1])) out.add(s);
            }
        }
        return out;
    }
}
