package io.github.lumpq.darkforest.rune;

/**
 * 플레이어에게 지금 적용 중인 룬입니다. {@code runes.yml}의 {@code levels}에 적힌 수치를 이름으로 읽습니다.
 *
 * <p>높은 등급은 낮은 등급의 값을 모두 이어받습니다. 갑옷 룬은 부위마다 등급이 다를 수 있으므로, 위력은 {@link #sum}으로
 * 더하고 시간이나 횟수는 {@link #number}로 읽습니다.
 */
@SuppressWarnings("unused")
public interface ActiveRune {
    /** @return 룬. 여러 부위에 새겼으면 등급이 가장 높은 것 */
    Rune rune();

    /** @return 같은 속성을 새긴 부위의 수. 무기와 활은 1 */
    int pieces();

    /**
     * 이 등급에서 쓸 수 있는 값인지 확인합니다.
     *
     * @param key 값의 이름
     * @return 적혀 있으면 {@code true}
     */
    boolean has(String key);

    /**
     * 가장 높은 등급의 값을 읽습니다.
     *
     * @param key 값의 이름
     * @return 값. 적혀 있지 않으면 0
     */
    double number(String key);

    /**
     * 새긴 부위의 값을 모두 더합니다.
     *
     * @param key 값의 이름
     * @return 합. 무기와 활은 {@link #number}와 같음
     */
    double sum(String key);
}
