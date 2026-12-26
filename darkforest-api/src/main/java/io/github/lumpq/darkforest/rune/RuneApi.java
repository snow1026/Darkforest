package io.github.lumpq.darkforest.rune;

import io.github.lumpq.darkforest.Darkforest;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

/**
 * 룬 서비스입니다. {@code runes.yml}에 정의된 룬을 만들고 장비에 새기며, 전투 효과를 확장합니다.
 *
 * <p>{@link RuneEffect}를 구현해 {@link #registerEffect}로 등록하면 새 속성을 추가하거나 있는 속성에 효과를 더할 수 있습니다.
 * 등록한 플러그인이 비활성화되면 자동으로 해제됩니다.
 *
 * <p>조작 메서드는 비용을 받지 않고 이벤트도 발생시키지 않으며, 전달한 아이템을 직접 수정합니다.
 * 관련 이벤트는 {@code io.github.lumpq.darkforest.rune.event} 패키지에 있습니다.
 */
@SuppressWarnings({"unused", "UnusedReturnValue"})
public interface RuneApi {
    /**
     * 실행 중인 룬 서비스를 반환합니다.
     *
     * @return 룬 API
     * @throws IllegalStateException Darkforest가 활성화되지 않은 경우
     */
    static RuneApi get() {
        return Darkforest.get().runes();
    }

    /** @return 룬이 켜져 있으면 {@code true}. 꺼져 있으면 새긴 룬의 효과가 적용되지 않음 */
    boolean isActive();

    // ---- 룬 ----

    /** @return 정의된 모든 속성. 수정할 수 없음 */
    Collection<RuneElement> elements();

    /** @return ID가 일치하는 속성. 없으면 {@code null} */
    RuneElement element(String id);

    /** @return 정의된 모든 룬. 수정할 수 없음 */
    Collection<Rune> all();

    /**
     * ID로 룬을 찾습니다.
     *
     * @param id {@code 속성:등급} 형식. 등급을 생략하면 가장 낮은 등급
     * @return 룬. 없으면 {@code null}
     */
    Rune find(String id);

    /** @return 한 등급 높은 룬. 가장 높은 등급이거나 정의되지 않은 룬이면 {@code null} */
    Rune next(Rune rune);

    /**
     * 다음 등급으로 올릴 때의 확률과 비용을 반환합니다. {@code RuneUpgradeEvent}에서 바뀌기 전의 값입니다.
     *
     * @param rune 확인할 룬
     * @return 강화 조건. 더 올릴 수 없으면 {@code null}
     */
    RuneUpgrade upgrade(Rune rune);

    /** @return 그 등급의 수치로 채운 기술 설명. 정의되지 않은 룬이면 빈 목록 */
    List<RuneSkill> skills(Rune rune);

    // ---- 아이템 ----

    /**
     * 룬 아이템을 만듭니다.
     *
     * @param rune 룬
     * @param amount 개수. 1~64
     * @return 새 아이템. 정의되지 않은 룬이면 {@code null}
     */
    ItemStack create(Rune rune, int amount);

    /**
     * 룬 아이템을 지급합니다. 인벤토리에 들어가지 않으면 플레이어 위치에 떨어뜨립니다.
     *
     * @param player 받을 플레이어
     * @param rune 룬
     * @param amount 개수
     * @return 지급했으면 {@code true}. 정의되지 않은 룬이거나 개수가 1보다 작으면 {@code false}
     */
    boolean give(Player player, Rune rune, int amount);

    /** @return 룬 아이템의 룬. 룬 아이템이 아니면 {@code null} */
    Rune runeOf(ItemStack item);

    /** @return 장비에 새긴 룬. 없으면 {@code null} */
    Rune engraved(ItemStack item);

    /** @return 이 장비에 새길 수 있는 룬이면 {@code true} */
    boolean canEngrave(ItemStack item, Rune rune);

    /**
     * 장비에 룬을 새기고 lore를 갱신합니다. 이미 새긴 룬은 사라집니다.
     *
     * @param item 수정할 장비
     * @param rune 새길 룬
     * @return 새겼으면 {@code true}. 새길 수 없는 장비나 룬이면 {@code false}
     */
    boolean engrave(ItemStack item, Rune rune);

    /**
     * 장비에 새긴 룬을 지웁니다. 룬 아이템은 돌려주지 않습니다.
     *
     * @param item 수정할 장비
     * @return 지웠으면 {@code true}. 새긴 룬이 없으면 {@code false}
     */
    boolean erase(ItemStack item);

    /**
     * 플레이어에게 룬 강화 창을 엽니다.
     *
     * @param player 창을 볼 플레이어
     * @return 열었으면 {@code true}. 룬 강화가 꺼져 있으면 {@code false}
     */
    boolean openUpgrade(Player player);

    /**
     * 플레이어에게 룬 각인 창을 엽니다.
     *
     * @param player 창을 볼 플레이어
     * @return 열었으면 {@code true}. 룬 각인이 꺼져 있으면 {@code false}
     */
    boolean openEngrave(Player player);

    // ---- 전투 ----

    /**
     * 손에 든 무기와 입은 갑옷에서 그 속성의 룬을 찾습니다. 봉인된 동안에는 찾지 못합니다.
     *
     * @param player 확인할 플레이어
     * @param element 속성 ID
     * @return 적용 중인 룬. 없으면 {@code null}
     */
    ActiveRune active(Player player, String element);

    /** @return 전투가 끝나기까지 남은 시간. 싸우고 있지 않으면 {@link Duration#ZERO} */
    Duration combat(Player player);

    /** @return 룬 때문에 걸린 상태. 해로운 것부터 */
    List<RuneStatus> statuses(LivingEntity entity);

    /**
     * 룬으로 해칠 수 있는 대상인지 확인합니다. PvP, 게임 모드, {@code combat.family} 설정, 길들인 동물을 함께 봅니다.
     *
     * @param caster 룬을 쓰는 플레이어
     * @param target 확인할 엔티티
     * @return 해칠 수 있으면 {@code true}
     */
    boolean canHarm(Player caster, Entity target);

    /**
     * 범위 기술이 맞힐 적을 가까운 순서로 찾습니다. 플레이어와 적대적인 몹만 찾습니다.
     *
     * @param caster 룬을 쓰는 플레이어
     * @param center 가운데
     * @param radius 반지름(블록)
     * @return 적 목록
     */
    List<LivingEntity> enemies(Player caster, Location center, double radius);

    /**
     * 방어구, 보호 인챈트, 저항을 무시하는 고정 피해를 줍니다. {@code combat.max-damage}를 넘지 않으며,
     * {@code RuneDamageEvent}가 먼저 발생합니다. 피해는 대상의 스레드에서 다음 틱에 들어갑니다.
     *
     * @param caster 피해를 주는 플레이어
     * @param target 맞을 엔티티
     * @param amount 피해
     */
    void damage(Player caster, LivingEntity target, double amount);

    /**
     * 체력을 회복시킵니다. 독과 같은 회복량 감소가 적용됩니다.
     *
     * @param entity 회복할 엔티티
     * @param amount 회복량
     */
    void heal(LivingEntity entity, double amount);

    /**
     * 엔티티가 지닌 룬을 모두 멈춥니다. 더 오래 남은 봉인이 있으면 그대로 둡니다.
     *
     * @param entity 대상
     * @param duration 시간
     */
    void seal(LivingEntity entity, Duration duration);

    /** @return 룬이 봉인되어 있으면 {@code true} */
    boolean isSealed(LivingEntity entity);

    /**
     * 엔티티를 움직이지도 행동하지도 못하게 합니다.
     *
     * @param entity 대상
     * @param duration 시간
     */
    void stun(LivingEntity entity, Duration duration);

    /**
     * 근접, 화살, 몬스터의 공격으로 주는 피해를 줄입니다. 여러 번 걸면 가장 큰 것만 적용됩니다.
     *
     * @param entity 대상
     * @param percent 줄일 비율(0~90)
     * @param duration 시간
     */
    void weaken(LivingEntity entity, double percent, Duration duration);

    /**
     * 재사용 대기를 확인하고, 쉬는 중이 아니면 다시 쉬기 시작합니다. 플레이어가 나갔다 들어와도 유지됩니다.
     *
     * @param owner 소유 플러그인
     * @param player 플레이어
     * @param id 기술 이름
     * @param duration 재사용 대기 시간
     * @return 지금 쓸 수 있으면 {@code true}
     */
    boolean tryUse(Plugin owner, Player player, String id, Duration duration);

    // ---- 효과 ----

    /**
     * 속성에 전투 효과를 등록합니다.
     *
     * @param effect 등록할 효과
     * @throws IllegalArgumentException ID가 올바르지 않거나 같은 속성에 이미 효과가 등록된 경우
     */
    void registerEffect(RuneEffect effect);

    /** 등록한 효과를 해제합니다. 등록되지 않은 효과면 아무것도 하지 않습니다. */
    void unregister(RuneEffect effect);

    /** 플러그인이 등록한 효과를 모두 해제합니다. */
    void unregisterAll(Plugin owner);

    /** @return 등록된 효과. 수정할 수 없음 */
    Collection<RuneEffect> effects();

    /** @return 속성에 등록된 효과. 없으면 {@code null} */
    RuneEffect effect(String element);
}
