package io.github.lumpq.darkforest.core.enhance.lore;

import com.google.common.collect.Multimap;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.enhance.EnhanceConfig;
import io.github.lumpq.darkforest.core.enhance.EnhanceEngine;
import io.github.lumpq.darkforest.enhance.Active;
import io.github.lumpq.darkforest.enhance.AttributeMod;
import io.github.lumpq.darkforest.enhance.Binding;
import io.github.lumpq.darkforest.enhance.EnhanceApi;
import io.github.lumpq.darkforest.enhance.EnhanceStat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/**
 * lore.stats.mode: minecraft - 바닐라 속성 툴팁("주로 쓰는 손에 있을 때:" 아래의 공격 피해/공격 속도/방어 등)과 똑같은 모양으로 표시합니다.
 * 아이템 기본 속성 + 인챈트(날카로움) + 강화 능력치를 전부 합산해서 계산하고,
 * 이름은 번역 키로 보내기 때문에 클라이언트 언어(한국어 등)로 바닐라와 똑같이 표시됩니다.
 *  - 공격 피해/공격 속도는 바닐라처럼 "플레이어 기본값(1.0 / 4.0) 포함 합계"를 진한 초록색으로 표시
 *  - 그 외 속성은 "+3 방어", "+50% 이동 속도" 처럼 파란색(감소는 빨간색)으로 표시
 */
public final class VanillaRenderer {
    private VanillaRenderer() {}

    private record Mod(Attribute attribute, AttributeModifier.Operation op, double amount, boolean base) {}

    private static final class Acc {
        double add;              // ADD_NUMBER 합
        double mulBase;          // ADD_SCALAR 합
        double mulTotalSum;      // MULTIPLY_SCALAR_1 합 (표시용)
        double mulTotalProduct = 1.0;   // Π(1 + x) (계산용)
        boolean base;            // 바닐라 기본 공격 피해/속도 modifier 포함 여부
    }

    private static final NamespacedKey BASE_DAMAGE = NamespacedKey.minecraft("base_attack_damage");
    private static final NamespacedKey BASE_SPEED = NamespacedKey.minecraft("base_attack_speed");

    /** 바닐라 툴팁의 슬롯 그룹 순서 */
    private static final List<String> GROUP_ORDER =
            List.of("any", "mainhand", "offhand", "hand", "feet", "legs", "chest", "head", "armor", "body");

    public static List<Component> render(EnhanceEngine enhance, EnhanceConfig.Rule rule, int level, ItemStack item) {
        EnhanceConfig.VanillaCfg cfg = enhance.config().lore().stats().vanilla();
        Map<String, List<Mod>> byGroup = new LinkedHashMap<>();

        collectItemModifiers(item, byGroup);
        if (cfg.includeEnchantments()) addEnchantments(item, byGroup);
        addStats(enhance, rule, level, item, byGroup);

        TextColor header = LoreParser.color(cfg.headerColor(), NamedTextColor.GRAY);
        TextColor baseColor = LoreParser.color(cfg.baseColor(), NamedTextColor.DARK_GREEN);
        TextColor plus = LoreParser.color(cfg.plusColor(), NamedTextColor.BLUE);
        TextColor minus = LoreParser.color(cfg.minusColor(), NamedTextColor.RED);

        List<Component> out = new ArrayList<>();
        for (String group : GROUP_ORDER) {
            List<Mod> mods = byGroup.get(group);
            if (mods == null || mods.isEmpty()) continue;
            List<Component> lines = groupLines(mods, baseColor, plus, minus);
            if (lines.isEmpty()) continue;
            if (cfg.blankLine()) out.add(Component.empty());
            out.add(Component.translatable("item.modifiers." + group).color(header)
                    .decoration(TextDecoration.ITALIC, false));
            out.addAll(lines);
        }
        return out;
    }

    // ------------------------------------------------------------ 수집
    private static void collectItemModifiers(ItemStack item, Map<String, List<Mod>> out) {
        ItemMeta meta = item.getItemMeta();
        Multimap<Attribute, AttributeModifier> custom = meta != null ? meta.getAttributeModifiers() : null;
        if (custom != null && !custom.isEmpty()) {
            // 아이템에 직접 지정된 modifier 가 있으면 바닐라와 마찬가지로 기본 속성을 대체함
            for (Map.Entry<Attribute, AttributeModifier> e : custom.entries()) {
                AttributeModifier m = e.getValue();
                out.computeIfAbsent(groupName(m.getSlotGroup()), ignored -> new ArrayList<>())
                        .add(new Mod(e.getKey(), m.getOperation(), m.getAmount(), isBase(m)));
            }
            return;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            for (var entry : DarkforestImpl.get().bridge().attributes().defaultModifiers(item, slot)) {
                AttributeModifier m = entry.modifier();
                out.computeIfAbsent(slotName(slot), ignored -> new ArrayList<>())
                        .add(new Mod(entry.attribute(), m.getOperation(), m.getAmount(), isBase(m)));
            }
        }
    }

    /** 날카로움: 공격 피해 +0.5 × 레벨 + 0.5 (기본 공격 피해가 있는 손 장비에만) */
    private static void addEnchantments(ItemStack item, Map<String, List<Mod>> out) {
        int sharp = item.getEnchantmentLevel(Enchantment.SHARPNESS);
        if (sharp <= 0) return;
        List<Mod> hand = out.get("mainhand");
        if (hand == null) return;
        boolean hasDamage = false;
        for (Mod m : hand)
            if (m.base() && m.attribute().equals(Attribute.ATTACK_DAMAGE)) {
                hasDamage = true;
                break;
            }
        if (hasDamage) hand.add(new Mod(Attribute.ATTACK_DAMAGE, AttributeModifier.Operation.ADD_NUMBER, 0.5 * sharp + 0.5, false));
    }

    /** 강화 능력치 중 attribute 로 표현되는 것들 */
    private static void addStats(EnhanceEngine enhance, EnhanceConfig.Rule rule, int level, ItemStack item, Map<String, List<Mod>> out) {
        for (EnhanceStat stat : EnhanceApi.get().stats()) {
            if (!stat.enabled()) continue;
            Binding b = stat.bindingFor(rule.name());
            if (b == null || !b.enabled() || !b.lore().shown()) continue;
            Active a = stat.active(rule, level);
            if (a == null) continue;
            List<AttributeMod> mods = stat.vanillaMods(a);
            if (mods.isEmpty() || isBonusDamage(enhance, rule, stat)) continue;   // 추가 피해는 속성 합계에 넣지 않음

            List<String> groups = new ArrayList<>();
            if (b.slots().isEmpty()) groups.add(slotName(Binding.naturalSlot(item.getType())));
            else for (EquipmentSlot s : b.slots()) groups.add(slotName(s));
            for (String g : groups) {
                for (AttributeMod m : mods) {
                    out.computeIfAbsent(g, ignored -> new ArrayList<>())
                            .add(new Mod(m.attribute(), m.operation(), m.amount(), false));
                }
            }
        }
    }

    /** 속성 툴팁에 합산하지 않고 "추가 피해" 줄로 따로 보여줄 능력치인지 */
    static boolean isBonusDamage(EnhanceEngine enhance, EnhanceConfig.Rule rule, EnhanceStat stat) {
        return stat.id().equals("damage-boost")
                && enhance.config().lore().stats().vanilla().bonusGroups().contains(rule.name());
    }

    // ------------------------------------------------------------ 줄 만들기
    private static List<Component> groupLines(List<Mod> mods, TextColor baseColor, TextColor plus, TextColor minus) {
        Map<Attribute, Acc> acc = new LinkedHashMap<>();
        for (Mod m : mods) {
            Acc a = acc.computeIfAbsent(m.attribute(), ignored -> new Acc());
            if (m.base()) a.base = true;
            switch (m.op()) {
                case ADD_NUMBER -> a.add += m.amount();
                case ADD_SCALAR -> a.mulBase += m.amount();
                default -> {
                    a.mulTotalSum += m.amount();
                    a.mulTotalProduct *= 1.0 + m.amount();
                }
            }
        }

        List<Component> lines = new ArrayList<>();
        for (Map.Entry<Attribute, Acc> en : acc.entrySet()) {
            Attribute attr = en.getKey();
            Acc a = en.getValue();
            if (a.base && (attr.equals(Attribute.ATTACK_DAMAGE) || attr.equals(Attribute.ATTACK_SPEED))) {
                // 바닐라: 플레이어 기본값을 더한 "합계"를 진한 초록색으로 표시
                double playerBase = attr.equals(Attribute.ATTACK_DAMAGE) ? 1.0 : 4.0;
                double v = (playerBase + a.add) * (1.0 + a.mulBase) * a.mulTotalProduct;
                lines.add(Component.text(" ").append(translated("equals", 0, v, attr)).color(baseColor)
                        .decoration(TextDecoration.ITALIC, false));
                continue;
            }
            addLine(lines, 0, a.add, attr, plus, minus);
            addLine(lines, 1, a.mulBase, attr, plus, minus);
            addLine(lines, 2, a.mulTotalSum, attr, plus, minus);
        }
        return lines;
    }

    private static void addLine(List<Component> lines, int op, double amount, Attribute attr,
                                TextColor plus, TextColor minus) {
        if (Math.abs(amount) < 1e-9) return;
        double shown = op == 0 ? amount : amount * 100.0;
        if (op == 0 && attr.equals(Attribute.KNOCKBACK_RESISTANCE)) shown = amount * 10.0;
        boolean positive = amount > 0;
        Component line = translated(positive ? "plus" : "take", op, Math.abs(shown), attr)
                .color(positive ? plus : minus).decoration(TextDecoration.ITALIC, false);
        lines.add(line);
    }

    /** attribute.modifier.<kind>.<op> 번역 키 (예: "+%s %s", "+%s%% %s") 에 수치와 속성 이름을 넣어 클라이언트가 번역 */
    private static Component translated(String kind, int op, double value, Attribute attr) {
        return Component.translatable("attribute.modifier." + kind + "." + op,
                Component.text(LoreParser.number(value, 2, false, false)),
                Component.translatable(attributeTranslationKey(DarkforestImpl.get().bridge().registries().attributeKey(attr))));
    }

    static String attributeTranslationKey(NamespacedKey key) {
        String namespace = key.getNamespace().equals("minecraft") ? "" : key.getNamespace() + ".";
        return "attribute.name." + namespace + key.getKey().replace('/', '.');
    }

    // ------------------------------------------------------------ 슬롯 이름
    private static boolean isBase(AttributeModifier m) {
        return BASE_DAMAGE.equals(m.getKey()) || BASE_SPEED.equals(m.getKey());
    }

    private static String slotName(EquipmentSlot slot) {
        return switch (slot) {
            case HAND -> "mainhand";
            case OFF_HAND -> "offhand";
            default -> slot.name().toLowerCase(Locale.ROOT);
        };
    }

    private static String groupName(EquipmentSlotGroup g) {
        if (g.equals(EquipmentSlotGroup.MAINHAND)) return "mainhand";
        if (g.equals(EquipmentSlotGroup.OFFHAND)) return "offhand";
        if (g.equals(EquipmentSlotGroup.HAND)) return "hand";
        if (g.equals(EquipmentSlotGroup.FEET)) return "feet";
        if (g.equals(EquipmentSlotGroup.LEGS)) return "legs";
        if (g.equals(EquipmentSlotGroup.CHEST)) return "chest";
        if (g.equals(EquipmentSlotGroup.HEAD)) return "head";
        if (g.equals(EquipmentSlotGroup.ARMOR)) return "armor";
        return "any";
    }
}
