package io.github.lumpq.darkforest.rune;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * 룬의 한 속성에 붙는 전투 효과입니다. {@link RuneApi#registerEffect}로 등록합니다.
 *
 * <p>구현체는 {@link #owner()}와 {@link #id()}, 그리고 필요한 메서드만 재정의하면 됩니다. 이름, 등급, 수치, 설명은
 * 모두 설정에서 읽습니다. {@code runes.yml}에 같은 ID의 속성이 없으면 {@link #defaultResource()}의 기본 설정을
 * {@code plugins/Darkforest/rune/<id>.yml}로 복사해 새 속성으로 추가합니다. 이미 있는 속성이면 기본 효과에 더해집니다.
 *
 * <p>{@link org.bukkit.event.Listener}도 구현했다면 등록할 때 이벤트까지 함께 등록됩니다. 모든 메서드는 {@code player}를
 * 소유한 스레드에서 호출됩니다. Folia에서 다른 엔티티를 직접 바꿀 때는 그 엔티티의 스레드에서 실행하세요.
 */
@SuppressWarnings("unused")
public interface RuneEffect {
    /** @return 효과를 소유한 플러그인 */
    Plugin owner();

    /** @return 효과가 붙을 속성의 ID. 영문 소문자, 숫자, {@code _}, {@code -}만 사용 */
    String id();

    /** @return 소유 플러그인 JAR 안의 기본 설정 경로. 없으면 {@code null} */
    default String defaultResource() { return "rune/" + id() + ".yml"; }

    /**
     * 공격이 들어가기 전에 피해에 곱할 값을 정합니다. 무기와 활의 룬에만 호출됩니다.
     *
     * @param player 공격한 플레이어
     * @param target 맞은 엔티티
     * @param rune 공격에 쓴 룬
     * @return 곱할 값. 그대로 두려면 1
     */
    default double damageMultiplier(Player player, LivingEntity target, ActiveRune rune) { return 1; }

    /**
     * 피해를 받기 전에 피해에 곱할 값을 정합니다. 무기를 들고 있거나 갑옷을 입고 있으면 호출됩니다.
     *
     * @param player 맞은 플레이어
     * @param rune 지닌 룬
     * @return 곱할 값. 그대로 두려면 1
     */
    default double receivedMultiplier(Player player, ActiveRune rune) { return 1; }

    /**
     * 공격이 맞은 뒤 호출됩니다. 무기와 활의 룬에만 호출되며, 룬이 준 피해로는 호출되지 않습니다.
     *
     * @param player 공격한 플레이어
     * @param target 맞은 엔티티
     * @param damage 실제로 들어간 피해
     * @param rune 공격에 쓴 룬
     */
    default void onHit(Player player, LivingEntity target, double damage, ActiveRune rune) {}

    /**
     * 적의 공격에 맞은 뒤 호출됩니다. 룬이 준 피해로는 호출되지 않습니다.
     *
     * @param player 맞은 플레이어
     * @param attacker 때린 엔티티. 화살이면 쏜 엔티티
     * @param damage 받은 피해
     * @param rune 지닌 룬
     */
    default void onHurt(Player player, LivingEntity attacker, double damage, ActiveRune rune) {}

    /**
     * 플레이어나 적대적인 몹을 처치한 뒤 호출됩니다.
     *
     * @param player 처치한 플레이어
     * @param victim 죽은 엔티티
     * @param rune 지닌 룬
     */
    default void onKill(Player player, LivingEntity victim, ActiveRune rune) {}

    /**
     * 전투 중에 0.5초마다 호출됩니다.
     *
     * @param player 전투 중인 플레이어
     * @param rune 지닌 룬
     */
    default void onCombatTick(Player player, ActiveRune rune) {}

    /**
     * 웅크려 정신집중해야 하는 시간을 정합니다.
     *
     * @param rune 지닌 룬
     * @return {@link #onFocus}까지 걸리는 틱. 쓰지 않으면 0
     */
    default int focusTicks(ActiveRune rune) { return 0; }

    /**
     * {@link #focusTicks} 동안 웅크린 뒤 호출됩니다.
     *
     * @param player 정신집중한 플레이어
     * @param rune 지닌 룬
     */
    default void onFocus(Player player, ActiveRune rune) {}

    /** 효과가 해제될 때 호출됩니다. */
    default void onUnload() {}
}
