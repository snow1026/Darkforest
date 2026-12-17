package io.github.lumpq.darkforest.common.gui;

import io.github.lumpq.darkforest.common.Common;
import io.github.lumpq.darkforest.platform.PlatformItems;
import io.github.lumpq.darkforest.platform.PlatformText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * 설정 파일(YAML)로 꾸미는 GUI 아이템 한 개: material / name / lore / hide-tooltip.
 * 강화(force) 창과 랜덤 인챈트(enchant) 창이 함께 사용합니다.
 * <p>
 * hideTooltip: true 면 마우스를 올려도 아이템 이름/lore 툴팁이 전혀 표시되지 않음 (필러 유리판 등에 사용)
 */
public record ConfigItem(Material material, String name, List<String> lore, boolean hideTooltip) {

    private static boolean hideTooltipWarned;

    /**
     * 설정 섹션 읽기. 섹션이 없으면 null.
     * @param hideDefault 설정에 hide-tooltip 이 없을 때의 기본값 (필러/장식은 true, 나머지는 false)
     * @param file        경고 메시지에 표시할 설정 파일 이름
     */
    public static ConfigItem parse(ConfigurationSection s, Material def, Logger log, boolean hideDefault, String file) {
        if (s == null) return null;
        String name = s.getString("material", def.name());
        Material m = Material.matchMaterial(name);
        if (m == null || m.isAir() || !m.isItem()) {
            log.warning("[" + file + "] 알 수 없는 material: " + name + " (" + def + " 사용)");
            m = def;
        }
        return new ConfigItem(m, s.getString("name"), s.getStringList("lore"), s.getBoolean("hide-tooltip", hideDefault));
    }

    /** 아이템 생성. blocks 는 lore 의 토큰 줄(<costs> 등)을 대체할 여러 줄, tokens 는 허용되는 토큰 이름들 */
    public ItemStack build(TagResolver res, Map<String, List<Component>> blocks, Set<String> tokens) {
        ItemStack it = new ItemStack(material);
        PlatformItems.editMeta(it, meta -> {
            if (name != null) PlatformText.displayName(meta, Common.mm(name, res));
            if (!lore.isEmpty()) PlatformText.lore(meta, expand(lore, res, blocks, tokens));
            if (hideTooltip) hideTooltip(meta);
        });
        return it;
    }

    /**
     * 일반 줄은 템플릿으로 파싱하고, 토큰 줄(<costs> 등)은 블록으로 확장 (내용이 없으면 그 줄을 지움).
     * 줄 전체가 &lt;이름&gt; 형태일 때만 토큰으로 취급합니다.
     */
    public static List<Component> expand(List<String> lines, TagResolver res, Map<String, List<Component>> blocks,
                                         Set<String> tokens) {
        List<Component> out = new ArrayList<>();
        for (String l : lines) {
            String t = l.trim();
            if (t.length() > 2 && t.charAt(0) == '<' && t.charAt(t.length() - 1) == '>') {
                String n = t.substring(1, t.length() - 1);
                List<Component> b = blocks.get(n);
                if (b != null) {
                    out.addAll(b);
                    continue;
                }
                if (tokens.contains(n)) continue;
            }
            out.add(Common.mm(l, res));
        }
        return out;
    }

    /** 툴팁 숨김 (ItemMeta#setHideTooltip). 서버 버전에 메서드가 없으면 한 번만 경고하고 무시 */
    private static void hideTooltip(ItemMeta meta) {
        try {
            ItemMeta.class.getMethod("setHideTooltip", boolean.class).invoke(meta, true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!hideTooltipWarned) {
                hideTooltipWarned = true;
                Common.plugin().getLogger().warning("[Darkforest] 이 서버 버전에서는 hide-tooltip 을 지원하지 않아 무시합니다.");
            }
        }
    }
}
