package io.github.lumpq.darkforest.cost;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;

/**
 * {@code items.yml}에서 {@code type}으로 쓰는 비용 종류입니다. {@link CostRegistry#register(CostType)}로 등록합니다.
 *
 * <pre>{@code
 * public record PointCost(Plugin owner) implements CostType {
 *     public String id() { return "points"; }
 *     public CostEntry parse(ConfigurationSection entry, CostItems items) {
 *         return new PointEntry(entry.getInt("amount", 1));
 *     }
 * }
 * }</pre>
 */
public interface CostType {
    /** @return 고유 ID. {@code items.yml}의 {@code type} 값 */
    String id();

    /** @return 소유 플러그인. 비활성화되면 자동으로 해제됨 */
    Plugin owner();

    /**
     * 설정 한 항목을 비용으로 바꿉니다.
     *
     * @param entry 비용 설정
     * @param items {@code items.yml}의 커스텀 아이템
     * @return 비용
     * @throws RuntimeException 설정이 잘못된 경우. 서버 로그에 남고 해당 비용은 지불할 수 없게 됨
     */
    CostEntry parse(ConfigurationSection entry, CostItems items);
}
