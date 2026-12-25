package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.common.math.Expr;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RecruitAlgorithmTest {
    private static final String DEFAULT = "1 + strength * (count - rank) / count";
    private static final List<Double> MEMBERS = List.of(4.4, 4.6, 3.3);

    private static List<RecruitAlgorithm.Weighted<Double>> weigh(String formula, double strength, Double... stars) {
        return RecruitAlgorithm.weigh(List.of(stars), rating -> rating, MEMBERS, 4.0, strength, formula);
    }

    @Test
    void idealRatingBringsTheFamilyAverageToTheTarget() {
        assertEquals(3.7, RecruitAlgorithm.ideal(MEMBERS, 4.0), 1e-9);
        assertEquals(4.0, RecruitAlgorithm.ideal(List.of(), 4.0), 1e-9);
    }

    @Test
    void closerCandidatesAreSlightlyMoreLikely() {
        var weighted = weigh(DEFAULT, 1, 5.0, 3.6, 1.0, 3.2);
        assertEquals(List.of(3.6, 3.2, 5.0, 1.0), weighted.stream().map(RecruitAlgorithm.Weighted::candidate).toList());
        for (int i = 1; i < weighted.size(); i++) assertTrue(weighted.get(i - 1).weight() > weighted.get(i).weight());
        assertEquals(2.0, weighted.getFirst().weight(), 1e-9);
        assertEquals(1.25, weighted.getLast().weight(), 1e-9);
    }

    @Test
    void equalRatingsAndZeroStrengthGiveEqualChances() {
        assertEquals(1, weigh(DEFAULT, 1, 3.0, 3.0, 3.0).stream().map(RecruitAlgorithm.Weighted::weight).distinct().count());
        assertEquals(1, weigh(DEFAULT, 0, 5.0, 3.6, 1.0).stream().map(RecruitAlgorithm.Weighted::weight).distinct().count());
    }

    @Test
    void picksInProportionAndSurvivesBrokenFormulas() {
        var weighted = weigh(DEFAULT, 1, 3.7, 1.0); // 가중치 2.0, 1.5
        assertEquals(3.7, RecruitAlgorithm.pick(weighted, 0.0));
        assertEquals(3.7, RecruitAlgorithm.pick(weighted, 0.57));
        assertEquals(1.0, RecruitAlgorithm.pick(weighted, 0.58));
        assertNotNull(RecruitAlgorithm.pick(weigh("잘못된 식", 1, 3.0, 4.0), 0.99));
        assertNull(RecruitAlgorithm.pick(List.of(), 0.5));
        assertNull(Expr.validate("exp(-distance * 5)", RecruitAlgorithm.VARIABLES));
    }

    @Test
    void reviveCostFollowsRemainingTimeAndDeaths() {
        long day = 86_400_000L;
        assertEquals(32, PylonMenus.reviveCost(32, 2, day, day, 1));
        assertEquals(16, PylonMenus.reviveCost(32, 2, day / 2, day, 1));
        assertEquals(64, PylonMenus.reviveCost(32, 2, day, day, 2));
        assertEquals(64, PylonMenus.reviveCost(32, 2, day / 2, day, 3));
        assertEquals(1, PylonMenus.reviveCost(32, 2, 1000, day, 1));
    }
}
