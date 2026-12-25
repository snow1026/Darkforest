package io.github.lumpq.darkforest.core.team;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GameResultTest {
    private static GameResult.Team team(String name, int destroyed, int kills, long eliminated) {
        GameResult.Team team = new GameResult.Team();
        team.name = name;
        team.destroyed = destroyed;
        team.kills = kills;
        team.eliminatedAt = eliminated;
        return team;
    }

    @Test
    void ranksByCriteriaInOrder() {
        var order = GameResult.ranking(List.of("pylons", "destroyed", "kills"), Map.of("a", 1, "b", 2));
        assertTrue(order.compare(team("b", 0, 0, 0), team("a", 9, 9, 0)) < 0);
        assertTrue(order.compare(team("c", 1, 0, 0), team("d", 0, 5, 0)) < 0);
        assertEquals(0, order.compare(team("c", 1, 3, 0), team("d", 1, 3, 0)));
    }

    @Test
    void sortsWinnerThenSurvivorsThenLatestEliminated() {
        Map<String, GameResult.Team> teams = Map.of("a", team("a", 9, 0, 100), "b", team("b", 0, 0, 200), "c", team("c", 0, 0, 0), "d", team("d", 1, 0, 0));
        assertEquals(List.of("c", "d", "b", "a"), GameResult.sorted(teams, "c", GameResult.ranking(List.of("destroyed"), Map.of())).stream().map(GameResult.Team::name).toList());
    }
}
