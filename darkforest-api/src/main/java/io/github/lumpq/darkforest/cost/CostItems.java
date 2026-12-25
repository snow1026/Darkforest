package io.github.lumpq.darkforest.cost;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** {@code items.yml}에 정의된 커스텀 아이템의 읽기 전용 목록입니다. */
public interface CostItems {
    /**
     * 아이템 정의를 찾습니다. {@code enhance_stone}처럼 밑줄로 적어도 {@code enhance-stone}을 찾습니다.
     *
     * @param id 아이템 ID
     * @return 정의. 없으면 {@code null}
     */
    Def get(String id);

    /** @return 정의된 아이템 ID */
    Collection<String> ids();

    /** 같은 아이템인지 판단할 때 비교하는 항목입니다. */
    enum MatchPart {
        /** 재질 */
        MATERIAL,
        /** custom_model_data 값 */
        CUSTOM_MODEL_DATA,
        /** item_model 값 */
        ITEM_MODEL,
        /** Darkforest가 넣은 아이템 ID */
        MARKER,
        /** 표시 이름 */
        NAME,
        /** 설정에 적은 PDC 값 */
        PDC
    }

    /**
     * 커스텀 아이템 정의입니다.
     *
     * @param id 아이템 ID
     * @param material 재질
     * @param name 표시 이름(MiniMessage). 없으면 {@code null}
     * @param lore 설명 줄(MiniMessage)
     * @param modelData custom_model_data 숫자 값
     * @param modelStrings custom_model_data 문자열 값
     * @param itemModel 직접 지정한 item_model. 없으면 {@code null}
     * @param texture SnowLib 아이템 텍스처 ID. 없으면 {@code null}
     * @param glow 반짝임 여부
     * @param match 같은 아이템인지 판단할 때 비교할 항목
     * @param pdc 아이템에 넣을 PDC 문자열
     */
    record Def(String id, Material material, String name, List<String> lore,
               List<Float> modelData, List<String> modelStrings, NamespacedKey itemModel, String texture,
               boolean glow, EnumSet<MatchPart> match, Map<NamespacedKey, String> pdc) {}
}
