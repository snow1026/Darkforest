package io.github.lumpq.darkforest.enhance;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.cost.CostEntry;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import io.github.lumpq.darkforest.enhance.lore.LoreSection;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * 장비 강화 서비스입니다.
 *
 * <p>{@link EnhanceStat} 또는 {@link EnhanceSkill}을 구현해 {@link #registerStat} / {@link #registerSkill}로 등록하면
 * 새 능력치와 특수 능력을 추가할 수 있습니다. 등록한 플러그인이 비활성화되면 자동으로 해제됩니다.
 * 관련 이벤트는 {@code io.github.lumpq.darkforest.enhance.event} 패키지에 있습니다.
 */
@SuppressWarnings("unused")
public interface EnhanceApi {
    /**
     * 실행 중인 강화 서비스를 반환합니다.
     *
     * @return 강화 API
     * @throws IllegalStateException Darkforest가 활성화되지 않은 경우
     */
    static EnhanceApi get() {
        return Darkforest.get().enhance();
    }

    // ---- 아이템 ----

    /** @return 강화가 켜져 있으면 {@code true}. 꺼져 있으면 모든 능력치와 특수 능력이 적용되지 않음 */
    boolean isActive();

    /** @return 강화할 수 있는 아이템이면 {@code true} */
    boolean isEnhanceable(ItemStack item);

    /** @return 현재 강화 단계. 강화되지 않았으면 0 */
    int level(ItemStack item);

    /** @return 아이템의 최대 강화 단계. 강화할 수 없으면 0 */
    int maxLevel(ItemStack item);

    /** @return 그룹에 별도 설정이 없을 때의 최대 강화 단계 */
    int maxLevel();

    /**
     * 강화 단계를 직접 설정하고 lore를 갱신합니다. 강화할 수 없는 아이템이면 아무것도 하지 않습니다.
     *
     * @param item 수정할 아이템
     * @param level 새 강화 단계
     */
    void setLevel(ItemStack item, int level);

    /**
     * 현재 설정으로 lore를 다시 만듭니다.
     *
     * @return lore가 바뀌었으면 {@code true}
     */
    boolean refreshLore(ItemStack item);

    /** @return 아이템이 속한 강화 그룹. 없으면 {@code null} */
    EnhanceRule rule(ItemStack item);

    /** @return 이름이 일치하는 강화 그룹. 없으면 {@code null} */
    EnhanceRule rule(String group);

    /** @return 장착 중인 1강 이상의 장비 목록 */
    List<EquippedItem> equipped(LivingEntity entity);

    /**
     * 다음 강화의 확률을 반환합니다. {@code EnhanceEvent}에서 바뀌기 전의 값입니다.
     *
     * @param item 확인할 아이템
     * @return 확률. 강화할 수 없거나 최대 단계면 {@code null}
     */
    EnhanceChance chance(ItemStack item);

    /**
     * 다음 강화에 필요한 비용을 반환합니다.
     *
     * @param item 확인할 아이템
     * @return 비용 목록. 무료이거나 강화할 수 없으면 빈 목록
     */
    List<CostEntry> costs(ItemStack item);

    /**
     * 플레이어에게 강화 창을 엽니다. 월드나 권한 제한에 걸리면 안내 메시지를 보냅니다.
     *
     * @param player 창을 볼 플레이어
     */
    void open(Player player);

    // ---- 능력치와 특수 능력 ----

    /**
     * 능력치를 등록합니다. {@link org.bukkit.event.Listener}도 구현했다면 이벤트까지 함께 등록됩니다.
     *
     * @throws IllegalArgumentException 같은 ID가 이미 등록된 경우
     */
    void registerStat(EnhanceStat stat);

    /**
     * 특수 능력을 등록합니다. {@link org.bukkit.event.Listener}도 구현했다면 이벤트까지 함께 등록됩니다.
     *
     * @throws IllegalArgumentException 같은 ID가 이미 등록된 경우
     */
    void registerSkill(EnhanceSkill skill);

    /** 등록한 효과를 해제합니다. 등록되지 않은 효과면 아무것도 하지 않습니다. */
    void unregister(EnhanceEffect effect);

    /** 플러그인이 등록한 효과, 비용 종류, lore 요소를 모두 해제합니다. */
    void unregisterAll(Plugin owner);

    /** @return 등록된 능력치. 수정할 수 없음 */
    Collection<EnhanceStat> stats();

    /** @return 등록된 특수 능력. 수정할 수 없음 */
    Collection<EnhanceSkill> skills();

    /** @return ID가 일치하는 능력치. 없으면 {@code null} */
    EnhanceStat stat(String id);

    /** @return ID가 일치하는 특수 능력. 없으면 {@code null} */
    EnhanceSkill skill(String id);

    /**
     * 효과의 설정 상태를 반환합니다.
     *
     * @return 설정 상태. 등록되지 않은 효과면 꺼진 상태
     */
    EffectState state(EnhanceEffect effect);

    // ---- lore ----

    /**
     * lore 템플릿에서 {@code <name>}으로 쓸 치환자를 등록합니다.
     *
     * @param owner 소유 플러그인
     * @param name 치환자 이름. 영문 소문자, 숫자, {@code _}, {@code -}만 사용
     * @param function 치환할 MiniMessage 문자열을 만드는 함수
     */
    void registerLorePlaceholder(Plugin owner, String name, Function<LoreContext, String> function);

    /**
     * {@code lore.layout}에 이름을 적어 배치할 수 있는 lore 구역을 등록합니다.
     *
     * @param owner 소유 플러그인
     * @param name 구역 이름
     * @param section 줄을 만드는 함수
     */
    void registerLoreSection(Plugin owner, String name, LoreSection section);

    /** @return 서버 설정의 기본 형식으로 만든 효과 설명 줄 */
    List<String> defaultLoreLines(EnhanceEffect effect, LoreContext context);

    // ---- 투사체 ----

    /**
     * 발사 순간의 강화 정보를 투사체에 기록합니다.
     *
     * @param arrow 기록할 투사체
     * @param weapon 발사한 무기
     * @param extra 능력으로 추가된 투사체면 {@code true}
     */
    void tagLaunch(AbstractArrow arrow, ItemStack weapon, boolean extra);

    /** 일반 발사를 처리합니다. 강화 정보를 기록한 뒤 각 능력치의 {@link EnhanceStat#onLaunch}를 호출합니다. */
    void handleLaunch(AbstractArrow arrow, LivingEntity shooter, ItemStack weapon);

    /** @return 투사체에 기록된 강화 정보. 없으면 {@code null} */
    LaunchInfo launchInfo(Projectile projectile);

    // ---- 설정 ----

    /** 능력치, 특수 능력, 비용 설정을 다시 읽습니다. */
    void reloadAll();
}
