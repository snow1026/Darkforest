package io.github.lumpq.darkforest.enhance;

import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import io.github.lumpq.darkforest.enhance.lore.LoreSpec;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Set;

/**
 * 강화 능력치와 특수 능력의 공통 계약입니다. 직접 구현하지 말고 {@link EnhanceStat} 또는 {@link EnhanceSkill}을 구현하세요.
 *
 * <p>구현체는 {@link #owner()}와 {@link #id()}만 제공하면 됩니다. 설정 읽기와 상태 보관은 Darkforest가 맡으며,
 * 상태 조회 메서드는 등록된 동안에만 의미 있는 값을 반환합니다.
 */
@SuppressWarnings("unused")
public interface EnhanceEffect {
    /** @return 효과를 소유한 플러그인 */
    Plugin owner();

    /** @return 고유 ID. 설정 파일 이름으로도 사용됨 */
    String id();

    /** @return {@code enhance/} 아래의 설정 폴더 이름 */
    String folder();

    // ---- 구현체가 재정의하는 부분 ----

    /** @return 소유 플러그인 JAR 안의 기본 설정 경로. 없으면 {@code null} */
    default String defaultResource() { return "enhance/" + folder() + "/" + id() + ".yml"; }

    /** @return 설정에 시작 단계가 없을 때의 최소 강화 단계. 음수면 최대 단계 */
    default int defaultMinLevel() { return 1; }

    /** 설정 파일을 읽을 때마다 {@code targets}보다 먼저 호출됩니다. */
    default void onConfigLoad(ConfigurationSection root) {}

    /**
     * {@code targets} 항목 하나에서 효과 전용 설정을 읽습니다.
     *
     * @return {@link Active#settings(Class)}로 꺼낼 불변 객체. 없으면 {@code null}
     */
    default Object parseSettings(ConfigurationSection entry) { return null; }

    /** @return 설정 파일에 lore 항목이 없을 때의 기본값 */
    default LoreSpec defaultLore() {
        return new LoreSpec(true, id(), null, null, "", 2, 1.0, List.of(), null, null);
    }

    /** @return 아이템 lore에 표시할 줄 */
    default List<Component> loreLines(LoreContext context) {
        return EnhanceApi.get().defaultLoreLines(this, context);
    }

    /** 효과가 해제될 때 호출됩니다. */
    default void onUnload() {}

    // ---- 설정 상태 조회 ----

    /** @see EffectState#enabled() */
    default boolean enabled() { return EnhanceApi.get().state(this).enabled(); }

    /** @see EffectState#groups() */
    default Set<String> groups() { return EnhanceApi.get().state(this).groups(); }

    /** @see EffectState#bindingFor(String) */
    default Binding bindingFor(String group) { return EnhanceApi.get().state(this).bindingFor(group); }

    /** @see EffectState#active(ItemStack) */
    default Active active(ItemStack item) { return EnhanceApi.get().state(this).active(item); }

    /** @see EffectState#active(EnhanceRule, int) */
    default Active active(EnhanceRule rule, int level) { return EnhanceApi.get().state(this).active(rule, level); }

    /** @see EffectState#activeForGroup(String, int) */
    default Active activeForGroup(String group, int level) {
        return EnhanceApi.get().state(this).activeForGroup(group, level);
    }

    /** @see EffectState#activeOn(LivingEntity) */
    default List<Active> activeOn(LivingEntity entity) { return EnhanceApi.get().state(this).activeOn(entity); }
}
