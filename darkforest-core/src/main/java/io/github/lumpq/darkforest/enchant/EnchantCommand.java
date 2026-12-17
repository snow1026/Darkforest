package io.github.lumpq.darkforest.enchant;

import io.github.lumpq.darkforest.command.SettingsCommand;
import io.github.lumpq.darkforest.enchant.api.EnchantApiEngine;
import io.github.lumpq.darkforest.platform.PlatformText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/**
 * /darkforest enchant ... (args 는 "enchant" 뒤부터)
 *   open                              랜덤 인챈트 창 열기
 *   info                              손에 든 아이템의 슬롯/고정/확률 확인
 *   roll                              (관리자) 손에 든 아이템을 비용 없이 굴리기
 *   setslots <수>                     (관리자) 손에 든 아이템의 슬롯 수 설정
 *   lock <인챈트> [permanent]         (관리자) 붙어 있는 인챈트를 고정
 *   unlock <인챈트>                   (관리자) 고정 해제 (영구 고정 포함)
 *   clear                             (관리자) 손에 든 아이템의 인챈트/슬롯/고정 정보 초기화
 *   setmax <수>                       (관리자) 최대 슬롯 수 변경 (enchant.yml count.max 저장)
 *   settings <항목...> [값]           (관리자) enchant.yml 설정 보기/변경
 */
public final class EnchantCommand {
    private static final List<String> SUBS = List.of("open", "info", "roll", "setslots", "lock", "unlock", "clear", "setmax", "settings");

    private final EnchantGui gui;

    public EnchantCommand(EnchantGui gui) { this.gui = gui; }

    public void handle(CommandSender sender, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "settings" -> SettingsCommand.handle(sender, "enchant", Arrays.copyOfRange(args, 1, args.length));
            case "setmax" -> {
                if (denied(sender)) return;
                if (args.length < 2) {
                    PlatformText.send(sender, Component.text(usage(label, "setmax <수>"), NamedTextColor.GRAY));
                    return;
                }
                SettingsCommand.handle(sender, "enchant", new String[]{"count", "max", args[1]});
            }
            case "open" -> {
                if (!(sender instanceof Player p)) {
                    PlatformText.send(sender, Component.text("플레이어만 사용할 수 있습니다.", NamedTextColor.RED));
                } else if (!p.hasPermission("darkforest.use")) {
                    PlatformText.send(p, Component.text("권한이 없습니다.", NamedTextColor.RED));
                } else {
                    gui.tryOpen(p);
                }
            }
            case "info" -> {
                Player p = player(sender);
                if (p != null) info(p);
            }
            case "roll" -> {
                if (denied(sender)) return;
                Player p = player(sender);
                if (p == null) return;
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (!Enchant.isEnchantable(hand)) {
                    PlatformText.send(sender, Component.text("인챈트할 수 없는 아이템입니다.", NamedTextColor.RED));
                    return;
                }
                Enchant.RollResult r = Enchant.roll(hand);
                p.getInventory().setItemInMainHand(hand);
                PlatformText.send(sender, Component.text("굴렸습니다: 인챈트 " + r.added().size() + "개, 저주 " + r.curses().size() + "개"
                        + (r.grew() ? ", 슬롯 " + r.capacityBefore() + " → " + r.capacityAfter() : ""), NamedTextColor.GREEN));
            }
            case "setslots" -> {
                if (denied(sender)) return;
                Player p = player(sender);
                if (p == null) return;
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType().isAir()) {
                    PlatformText.send(sender, Component.text("손에 아이템을 들어 주세요.", NamedTextColor.RED));
                    return;
                }
                int n;
                try {
                    n = Integer.parseInt(args.length > 1 ? args[1] : "");
                } catch (NumberFormatException e) {
                    PlatformText.send(sender, Component.text(usage(label, "setslots <수>"), NamedTextColor.GRAY));
                    return;
                }
                Enchant.setCapacity(hand, n);
                p.getInventory().setItemInMainHand(hand);
                PlatformText.send(sender, Component.text("슬롯을 " + Enchant.state(hand).capacity() + "개로 설정했습니다.", NamedTextColor.GREEN));
            }
            case "lock", "unlock" -> {
                if (denied(sender)) return;
                Player p = player(sender);
                if (p == null) return;
                ItemStack hand = p.getInventory().getItemInMainHand();
                Enchantment e = args.length > 1 ? Enchant.enchantmentOf(args[1]) : null;
                if (e == null) {
                    PlatformText.send(sender, Component.text(usage(label, sub + " <인챈트>" + (sub.equals("lock") ? " [permanent]" : "")), NamedTextColor.GRAY));
                    return;
                }
                boolean ok = sub.equals("lock")
                        ? Enchant.lock(hand, e, args.length > 2 && args[2].equalsIgnoreCase("permanent"))
                        : Enchant.unlock(hand, e);
                if (ok) p.getInventory().setItemInMainHand(hand);
                PlatformText.send(sender, Component.text(ok ? "적용했습니다." : "해당 인챈트가 없거나 이미 처리된 상태입니다.",
                        ok ? NamedTextColor.GREEN : NamedTextColor.RED));
            }
            case "clear" -> {
                if (denied(sender)) return;
                Player p = player(sender);
                if (p == null) return;
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType().isAir()) {
                    PlatformText.send(sender, Component.text("손에 아이템을 들어 주세요.", NamedTextColor.RED));
                    return;
                }
                Enchant.clear(hand);
                p.getInventory().setItemInMainHand(hand);
                PlatformText.send(sender, Component.text("초기화했습니다.", NamedTextColor.GREEN));
            }
            default -> PlatformText.send(sender, Component.text(
                    usage(label, "<" + String.join("|", SUBS) + ">"), NamedTextColor.GRAY));
        }
    }

    private void info(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!Enchant.isEnchantable(hand)) {
            PlatformText.send(p, Component.text("인챈트할 수 없는 아이템입니다.", NamedTextColor.RED));
            return;
        }
        Enchant.State st = Enchant.state(hand);
        boolean slots = Enchant.config().display().showSlotCount() || p.hasPermission("darkforest.admin");
        PlatformText.send(p, Component.text("[" + hand.getType() + "]"
                + (slots ? " 슬롯 " + st.capacity() + "/" + Enchant.config().count().max() + " ·" : "")
                + " 굴린 횟수 " + st.rolls() + " · 고정 " + st.locks().size() + "개", NamedTextColor.YELLOW));
        if (slots) PlatformText.send(p, Component.text(String.format(Locale.ROOT, "다음 슬롯 확장 확률: %.2f%%  (남은 빈 슬롯 %d)",
                Enchant.growthChance(hand, st), Enchant.freeSlots(st)), NamedTextColor.GRAY));
        for (Component line : Enchant.enchantLines(hand, st)) PlatformText.send(p, line);
    }

    private boolean denied(CommandSender sender) {
        if (sender.hasPermission("darkforest.admin")) return false;
        PlatformText.send(sender, Component.text("권한이 없습니다.", NamedTextColor.RED));
        return true;
    }

    private Player player(CommandSender sender) {
        if (sender instanceof Player p) return p;
        PlatformText.send(sender, Component.text("플레이어만 사용할 수 있습니다.", NamedTextColor.RED));
        return null;
    }

    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[0].equalsIgnoreCase("settings")) {
            return SettingsCommand.complete(sender, "enchant", Arrays.copyOfRange(args, 1, args.length));
        }
        List<String> out = new ArrayList<>();
        String typed = args.length > 0 ? args[args.length - 1].toLowerCase(Locale.ROOT) : "";
        if (args.length == 1) {
            for (String s : SUBS) if (s.startsWith(typed)) out.add(s);
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("lock") || args[0].equalsIgnoreCase("unlock"))
                && sender instanceof Player p) {
            for (Map.Entry<Enchantment, Integer> en : p.getInventory().getItemInMainHand().getEnchantments().entrySet()) {
                String k = Enchant.keyOf(en.getKey());
                String shortKey = k.startsWith("minecraft:") ? k.substring(10) : k;
                if (shortKey.startsWith(typed)) out.add(shortKey);
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("lock") && "permanent".startsWith(typed)) {
            out.add("permanent");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("setslots")) {
            for (int i = 1; i <= EnchantApiEngine.maxCapacity(); i++) if (String.valueOf(i).startsWith(typed)) out.add(String.valueOf(i));
        }
        return out;
    }

    private static String usage(String label, String arguments) {
        String prefix = label.equalsIgnoreCase("darkforest") || label.equalsIgnoreCase("df")
                ? "/" + label + " enchant" : "/" + label;
        return "사용법: " + prefix + " " + arguments;
    }
}
