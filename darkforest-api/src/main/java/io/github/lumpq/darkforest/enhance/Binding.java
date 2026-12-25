package io.github.lumpq.darkforest.enhance;

import io.github.lumpq.darkforest.enhance.lore.LoreSpec;
import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;

import java.util.List;
import java.util.Map;

/**
 * 효과 설정 파일의 {@code targets} 항목을 강화 그룹 하나에 대해 읽은 결과입니다.
 *
 * @param group 강화 그룹 이름. 모든 그룹이면 {@code *}
 * @param enabled 이 그룹에서 켜져 있는지 여부
 * @param minLevel 적용되기 시작하는 단계. 음수면 최대 단계
 * @param curve 단계별 수치
 * @param slots 적용되는 장착 위치. 비어 있으면 아이템의 기본 위치
 * @param settings {@link EnhanceEffect#parseSettings}가 만든 객체. 없으면 {@code null}
 * @param params 설정에 적힌 숫자, 문자열, 참/거짓 값
 * @param lore lore 표시 설정
 */
public record Binding(String group, boolean enabled, int minLevel, Curve curve,
                      List<EquipmentSlot> slots, Object settings,
                      Map<String, Object> params, LoreSpec lore) {
    /**
     * 적용되기 시작하는 실제 단계를 계산합니다.
     *
     * @param itemMax 아이템의 최대 강화 단계
     * @return 시작 단계
     */
    public int minLevelFor(int itemMax) { return minLevel < 0 ? itemMax : minLevel; }

    /**
     * 이 위치에 장착했을 때 효과가 적용되는지 확인합니다.
     *
     * @param slot 장착 위치
     * @param material 아이템 재질
     * @return 적용되면 {@code true}
     */
    public boolean allows(EquipmentSlot slot, Material material) {
        return slots.isEmpty() ? slot == naturalSlot(material) : slots.contains(slot);
    }

    /**
     * 아이템의 기본 장착 위치를 반환합니다.
     *
     * @param material 아이템 재질
     * @return 방어구는 해당 부위, 무기와 도구는 주로 쓰는 손
     */
    public static EquipmentSlot naturalSlot(Material material) {
        String name = material.name();
        if (name.endsWith("_HELMET")) return EquipmentSlot.HEAD;
        if (name.endsWith("_CHESTPLATE") || name.equals("ELYTRA")) return EquipmentSlot.CHEST;
        if (name.endsWith("_LEGGINGS")) return EquipmentSlot.LEGS;
        if (name.endsWith("_BOOTS")) return EquipmentSlot.FEET;
        if (name.endsWith("_HORSE_ARMOR") || name.endsWith("_NAUTILUS_ARMOR")) return EquipmentSlot.BODY;
        return EquipmentSlot.HAND;
    }
}
