package io.github.lumpq.darkforest.core.team;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** game/history/&lt;시각&gt;.json: 승패가 정해진 게임 한 판의 기록 */
public final class GameResult {
    /** 가문 하나의 기록 */
    public static final class Team {
        String name = "";
        /** 파괴한 적 파일런 */
        int destroyed;
        /** 잃은 파일런 */
        int lost;
        int kills;
        int deaths;
        int members;
        /** 합병한 가문. 살아남았으면 빈 문자열 */
        String mergedInto = "";
        /** 파일런이 없을 때 리더가 죽어 사라졌는지 */
        boolean ruined;
        /** 탈락한 시각. 살아남았으면 0 */
        long eliminatedAt;

        public String name() { return name; }
        public int destroyed() { return destroyed; }
        public int lost() { return lost; }
        public int kills() { return kills; }
        public int deaths() { return deaths; }
        public int members() { return members; }
        public String mergedInto() { return mergedInto; }
        public boolean ruined() { return ruined; }

        /** 탈락한 이유. 살아남았으면 빈 문자열 */
        public String fate() { return !eliminated() ? "" : !mergedInto.isEmpty() ? mergedInto + "에 합병" : ruined ? "가문의 파멸" : "탈락"; }
        public boolean eliminated() { return eliminatedAt > 0; }
    }

    String winner = "";
    String reason = "";
    String startedAt = "";
    String endedAt = "";
    long length;
    List<Team> teams = new ArrayList<>();

    /** 무승부면 빈 문자열 */
    public String winner() { return winner; }
    public String endedAt() { return endedAt; }
    public long length() { return length; }
    /** 순위 순서 */
    public List<Team> teams() { return teams; }

    /**
     * 제한 시간이 지났을 때의 순위. 앞에 적은 기준부터 비교하고 모두 같으면 0
     *
     * @param pylons 가문 이름(소문자) → 지금 가진 파일런 개수
     */
    static Comparator<Team> ranking(List<String> criteria, Map<String, Integer> pylons) {
        Comparator<Team> order = Comparator.comparingInt(team -> 0);
        for (String criterion : criteria) {
            order = order.thenComparing(switch (criterion.trim().toLowerCase(java.util.Locale.ROOT)) {
                case "pylons" -> Comparator.comparingInt((Team team) -> pylons.getOrDefault(team.name.toLowerCase(java.util.Locale.ROOT), 0)).reversed();
                case "destroyed" -> Comparator.comparingInt((Team team) -> team.destroyed).reversed();
                case "kills" -> Comparator.comparingInt((Team team) -> team.kills).reversed();
                case "members" -> Comparator.comparingInt((Team team) -> team.members).reversed();
                case "deaths" -> Comparator.comparingInt((Team team) -> team.deaths); // 적을수록 위
                default -> Comparator.comparingInt(team -> 0);
            });
        }
        return order;
    }

    /** 승자, 살아남은 가문, 늦게 탈락한 순서 */
    static List<Team> sorted(Map<String, Team> teams, String winner, Comparator<Team> ranking) {
        List<Team> out = new ArrayList<>(new HashMap<>(teams).values());
        out.sort(Comparator.comparing((Team team) -> !team.name.equalsIgnoreCase(winner)).thenComparing(Team::eliminated)
                .thenComparing(Comparator.comparingLong((Team team) -> team.eliminatedAt).reversed()).thenComparing(ranking).thenComparing(Team::name));
        return out;
    }
}
