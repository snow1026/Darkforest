package io.github.lumpq.darkforest.core.council;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 가문 투표 하나. info/votes.json 에 저장합니다. */
public final class Vote {
    /** @param target 이 선택지로 결정되었을 때의 대상. 의견만 묻는 투표면 빈 문자열 */
    public record Option(String label, String target) {}

    /**
     * @param winners 결정된 선택지의 순서. 부결이면 비어 있음
     * @param reason 부결된 이유(메시지 키). 가결이면 빈 문자열
     */
    public record Outcome(List<Integer> winners, String reason) {
        public boolean passed() { return !winners.isEmpty(); }
    }

    String id = "";
    /** 명령어에 쓰는 번호 */
    int number;
    String family = "";
    /** leader, kick, redeem, question */
    String type = "";
    String question = "";
    /** 리더 교체와 추방의 대상 */
    String target = "";
    String starter = "";
    long createdAt;
    long endsAt;
    /** 리더의 승인을 기다리는 중. 이때 options 는 승인과 거부 */
    boolean approval;
    /** 승인을 기다리는 결정의 대상 */
    List<String> decided = new ArrayList<>();
    List<Option> options = new ArrayList<>();
    /** 이름(소문자) → 고른 선택지 */
    Map<String, Integer> ballots = new HashMap<>();
    String channelId = "";
    String messageId = "";
    /** 메시지를 올리는 중에 끝났을 때, 올린 뒤 결과로 고치기 위해 남겨 둠 */
    transient String closed;
    transient String outcome;

    public String id() { return id; }
    public int number() { return number; }
    public String family() { return family; }
    public String question() { return question; }
    public String starter() { return starter; }
    public long endsAt() { return endsAt; }
    public boolean approval() { return approval; }
    public String messageId() { return messageId; }
    public List<Option> options() { return List.copyOf(options); }

    static String key(String name) { return name.toLowerCase(Locale.ROOT); }

    /** 지금도 투표할 수 있는 사람의 표만 셈 */
    int count(int option, List<String> voters) {
        return (int) voters.stream().filter(name -> ballots.getOrDefault(key(name), -1) == option).count();
    }

    int voted(List<String> voters) { return (int) voters.stream().filter(name -> ballots.containsKey(key(name))).count(); }

    /**
     * 표를 셈
     *
     * @param voters 투표할 수 있는 사람
     * @param quorum 투표해야 하는 사람의 비율(%)
     * @param pass 첫 번째 선택지(찬성)가 받아야 하는 표의 비율(%). 0이면 가장 많은 표를 받은 선택지로 결정
     * @param picks 결정할 선택지 수
     * @param leader 표가 같을 때 결정할 사람. 정하지 않으면 null
     */
    Outcome tally(List<String> voters, double quorum, double pass, int picks, String leader) {
        int voted = voted(voters);
        if (voted == 0 || voted * 100d < quorum * voters.size() - 1e-9) return new Outcome(List.of(), "quorum");
        if (pass > 0) return count(0, voters) * 100d >= pass * voted - 1e-9 ? new Outcome(List.of(0), "") : new Outcome(List.of(), "rejected");
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < options.size(); i++) if (count(i, voters) > 0) order.add(i);
        int favorite = leader == null ? -1 : ballots.getOrDefault(key(leader), -1);
        order.sort(Comparator.comparingInt((Integer option) -> -count(option, voters)).thenComparing(option -> option != favorite));
        if (order.size() < picks) return new Outcome(List.of(), "quorum");
        if (order.size() > picks) {
            int last = order.get(picks - 1);
            boolean tied = count(last, voters) == count(order.get(picks), voters);
            if (tied && last != favorite) return new Outcome(List.of(), "tie");
        }
        return new Outcome(List.copyOf(order.subList(0, picks)), "");
    }
}
