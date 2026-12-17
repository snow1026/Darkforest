package io.github.lumpq.darkforest.force.api;

import io.github.lumpq.darkforest.force.lore.LoreSpec;
import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;

import java.util.List;
import java.util.Map;

/**
 * yml targets 의 한 항목(그룹 하나)에 대한 설정
 *  params : 항목에 적힌 단순 값(숫자/문자/불린) 전체 -> lore 치환자로 사용
 *  lore   : 항목별 lore 설정(파일 최상단 lore 와 합쳐진 결과)
 */
public record Binding(String group, boolean enabled, int minLevel, Curve curve,
                      List<EquipmentSlot> slots, Object settings,
                      Map<String, Object> params, LoreSpec lore) {

    /** minLevel 이 음수면 아이템의 최대 강화 */
    public int minLevelFor(int itemMax) { return minLevel < 0 ? itemMax : minLevel; }

    /** slots 를 지정하지 않으면 아이템의 기본 위치에서만 적용 */
    public boolean allows(EquipmentSlot slot, Material material) {
        return slots.isEmpty() ? slot == ForceApiEngine.naturalSlot(material) : slots.contains(slot);
    }
}
