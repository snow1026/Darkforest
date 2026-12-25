package io.github.lumpq.darkforest.core.common.gui;

import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.texture.Textures;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.ItemTexture;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * 설정 파일(YAML)로 꾸미는 GUI 아이템 한 개입니다. 강화 창과 랜덤 인챈트 창이 함께 사용합니다.
 *
 * @param hideTooltip 마우스를 올려도 이름과 lore를 표시하지 않음
 * @param texture 리소스팩을 적용한 플레이어에게 보여 줄 텍스처. 없으면 null
 */
public record ConfigItem(Material material, String name, List<String> lore, boolean hideTooltip, String texture) {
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
        String texture = s.getString("texture", "");
        return new ConfigItem(m, s.getString("name"), s.getStringList("lore"),
                s.getBoolean("hide-tooltip", hideDefault), texture.isBlank() ? null : Textures.id(texture));
    }

    /**
     * 아이템 생성. blocks 는 lore 의 토큰 줄(<costs> 등)을 대체할 여러 줄, tokens 는 허용되는 토큰 이름들
     *
     * @param textured 보는 플레이어가 리소스팩을 적용했는지
     */
    public SnowItem build(Var vars, Map<String, List<String>> blocks, Set<String> tokens, boolean textured) {
        SnowItem item = SnowItem.of(material);
        if (name != null) item.name(Mini.mm(name, vars));
        List<String> lines = expand(lore, vars, blocks, tokens);
        while (!lines.isEmpty() && lines.getFirst().isBlank()) lines.removeFirst(); // 토큰에 내용이 없어 맨 위에 남은 빈 줄
        if (!lines.isEmpty()) item.lore(lines.toArray(String[]::new));
        if (hideTooltip) item.hideTooltip();
        if (textured && texture != null) item.texture(ItemTexture.fromId(texture));
        return item;
    }

    /**
     * 일반 줄은 템플릿으로 파싱하고, 토큰 줄(<costs> 등)은 블록으로 확장 (내용이 없으면 그 줄을 지움).
     * 줄 전체가 &lt;이름&gt; 형태일 때만 토큰으로 취급합니다.
     */
    public static List<String> expand(List<String> lines, Var vars, Map<String, List<String>> blocks, Set<String> tokens) {
        List<String> out = new ArrayList<>();
        for (String l : lines) {
            String t = l.trim();
            if (t.length() > 2 && t.charAt(0) == '<' && t.charAt(t.length() - 1) == '>') {
                String n = t.substring(1, t.length() - 1);
                List<String> b = blocks.get(n);
                if (b != null) {
                    out.addAll(b);
                    continue;
                }
                if (tokens.contains(n)) continue;
            }
            out.add(Mini.mm(l, vars));
        }
        return out;
    }

    /** 기존 lore 위나 아래에 안내 줄을 붙임 */
    public static List<String> attach(List<String> lore, List<String> info, boolean top, String separator) {
        List<String> out = new ArrayList<>(top ? info : lore);
        if (!separator.isEmpty() && !lore.isEmpty() && !info.isEmpty()) out.add(separator);
        out.addAll(top ? lore : info);
        return out;
    }
}
