package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.common.math.Expr;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 팀원 뽑기 확률입니다. 후보를 넣었을 때의 가문 평균 별점이 목표에 가까운 순서로 순위를 매기고, 설정한 수식으로 가중치를 구합니다.
 *
 * <p>예: 구성원이 4.4, 4.6, 3.3이고 목표가 4.0이면 네 번째 구성원의 이상적인 별점은 4.0×4-(4.4+4.6+3.3) = 3.7입니다.
 */
public final class RecruitAlgorithm {
    /** 수식에서 쓸 수 있는 변수 */
    public static final Set<String> VARIABLES = Set.of("rank", "count", "distance", "rating", "average", "ideal", "target", "members", "strength");

    /** @param weight 뽑힐 확률에 비례하는 값 */
    public record Weighted<T>(T candidate, double rating, double weight) {}

    public interface Rating<T> { double of(T candidate); }

    private RecruitAlgorithm() {}

    /** 이상적인 별점. 구성원이 없으면 목표 그대로 */
    static double ideal(List<Double> members, double target) {
        return target * (members.size() + 1) - members.stream().mapToDouble(Double::doubleValue).sum();
    }

    static <T> List<Weighted<T>> weigh(List<T> candidates, Rating<T> rating, List<Double> members, double target, double strength, String formula) {
        double sum = members.stream().mapToDouble(Double::doubleValue).sum();
        double ideal = ideal(members, target);
        record Entry<T>(T candidate, double rating, double average) {}
        List<Entry<T>> order = new ArrayList<>();
        for (T candidate : candidates) {
            double stars = rating.of(candidate);
            order.add(new Entry<>(candidate, stars, (sum + stars) / (members.size() + 1)));
        }
        order.sort(Comparator.comparingDouble(entry -> Math.abs(entry.average() - target)));
        List<Weighted<T>> out = new ArrayList<>();
        int rank = 0;
        for (int i = 0; i < order.size(); i++) {
            Entry<T> entry = order.get(i);
            double distance = Math.abs(entry.average() - target);
            // 별점이 같은 후보는 확률도 같게 함
            if (i > 0 && Math.abs(distance - Math.abs(order.get(i - 1).average() - target)) > 1e-9) rank = i;
            Map<String, Double> vars = new HashMap<>();
            vars.put("rank", (double) rank);
            vars.put("count", (double) order.size());
            vars.put("distance", distance);
            vars.put("rating", entry.rating());
            vars.put("average", entry.average());
            vars.put("ideal", ideal);
            vars.put("target", target);
            vars.put("members", (double) members.size());
            vars.put("strength", strength);
            double weight = Expr.eval(formula, vars);
            out.add(new Weighted<>(entry.candidate(), entry.rating(), Double.isFinite(weight) && weight > 0 ? weight : 0));
        }
        return out;
    }

    /** @param roll 0 이상 1 미만 */
    static <T> T pick(List<Weighted<T>> weighted, double roll) {
        if (weighted.isEmpty()) return null;
        double total = weighted.stream().mapToDouble(Weighted::weight).sum();
        if (total <= 0) return weighted.get((int) (roll * weighted.size())).candidate();
        double left = roll * total;
        for (Weighted<T> entry : weighted) {
            left -= entry.weight();
            if (left < 0) return entry.candidate();
        }
        return weighted.getLast().candidate();
    }
}
