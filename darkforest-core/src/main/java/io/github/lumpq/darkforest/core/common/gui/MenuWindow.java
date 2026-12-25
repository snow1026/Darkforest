package io.github.lumpq.darkforest.core.common.gui;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.texture.Textures;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.GuiTexture;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * yml로 꾸미는 창. title, rows, design, filler 항목을 읽어 배경이나 채움 아이템까지 적용한 빈 창을 만듭니다.
 *
 * @param file 경고 메시지에 표시할 설정 파일 이름
 */
public record MenuWindow(DarkforestImpl darkforest, String file) {
    /** @param slots 보여 줄 버튼의 칸. 줄 수에 맞는 배경이 있으면 이 칸에만 frame 모양의 테두리를 그림 */
    public SnowGui open(Player player, ConfigurationSection s, Var vars, List<Integer> slots, String frame) {
        Map<Integer, String> frames = new LinkedHashMap<>();
        for (int slot : slots) frames.put(slot, frame);
        return open(player, s, vars, frames, Map.of());
    }

    /**
     * @param frames 칸 → 테두리 종류
     * @param links 칸 → 그 칸에서 뻗는 선의 방향. {@link Textures#title} 참고
     */
    public SnowGui open(Player player, ConfigurationSection s, Var vars, Map<Integer, String> frames, Map<Integer, Integer> links) {
        int rows = Math.clamp(s.getInt("rows", 3), 1, 6);
        boolean design = s.getBoolean("design.enable", true);
        String title = Mini.mm(s.getString("title", ""), vars);
        String shown = s.getBoolean("design.show-title", true) ? title : "";
        String board = design ? darkforest.textures().title(player, s.getString("design.name", ""), rows, frames, links, shown) : null;
        if (board != null) return base(board, rows);
        GuiTexture texture = design && rows == s.getInt("design.rows", rows) ? darkforest.textures().gui(player, s.getString("design.name", "")) : null;
        SnowGui gui = base(texture == null ? title : darkforest.textures().heading(s.getString("design.name", ""), shown), rows);
        if (texture != null) gui.texture(texture);
        else if (s.getBoolean("filler.enabled", true)) gui.fill(icon(player, s.getConfigurationSection("filler"), vars));
        return gui;
    }

    private SnowGui base(String title, int rows) {
        return SnowGui.of(darkforest.plugin(), title).rows(rows).lockPlayerInventory().clickCooldown(4);
    }

    public SnowItem icon(Player player, ConfigurationSection s, Var vars) {
        ConfigItem item = ConfigItem.parse(s, Material.GRAY_STAINED_GLASS_PANE, darkforest.plugin().getLogger(), false, file);
        return item == null ? SnowItem.of(Material.GRAY_STAINED_GLASS_PANE).name(" ") : item.build(vars, Map.of(), Set.of(), darkforest.textures().visibleTo(player));
    }
}
