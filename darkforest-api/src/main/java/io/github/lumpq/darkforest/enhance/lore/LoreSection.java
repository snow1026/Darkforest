package io.github.lumpq.darkforest.enhance.lore;

import io.github.lumpq.darkforest.enhance.EnhanceRule;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 강화 아이템 lore에 배치할 수 있는 사용자 정의 구역입니다. */
@FunctionalInterface
public interface LoreSection {
    /** @return 표시할 줄. 없으면 빈 목록 */
    List<Component> render(EnhanceRule rule, int level, ItemStack item);
}
