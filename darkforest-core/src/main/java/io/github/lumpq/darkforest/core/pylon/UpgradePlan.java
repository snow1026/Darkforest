package io.github.lumpq.darkforest.core.pylon;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * pylon.yml의 강화 설정을 읽은 결과. 트리 방식은 항목마다, 일반 방식은 단계마다 노드 하나이며 일반 방식의 노드는 앞 단계를
 * 조건으로 가집니다. 서버 상태에 의존하지 않습니다.
 */
final class UpgradePlan {
    static final String LEVEL = "level";

    /** 비용 하나. 셋 중 하나만 사용 */
    record Cost(String material, String item, boolean levels, int amount) {
        Cost times(double factor) { return new Cost(material, item, levels, (int) Math.min(Integer.MAX_VALUE, Math.ceil(amount * factor - 1e-9))); }
    }

    /**
     * @param slot 트리 창에서의 위치. 일반 방식이면 -1
     * @param requires 모두 해금해야 하는 항목
     * @param requiresAny 하나 이상 해금해야 하는 항목. 비어 있으면 조건 없음
     * @param finale 나머지를 모두 최대로 올려야 나타나는 항목
     */
    record Node(String id, int slot, int maxLevel, double chance, double costMultiplier, Set<String> requires, Set<String> requiresAny, boolean finale, List<Cost> costs,
                Map<String, Double> numbers, Map<String, List<String>> lists, ConfigurationSection look) {
        /** @param level 올리려는 단계. 1부터 */
        List<Cost> costAt(int level) { return costs.stream().map(cost -> cost.times(Math.pow(costMultiplier, level - 1))).toList(); }

        Set<String> parents() {
            Set<String> all = new LinkedHashSet<>(requires);
            all.addAll(requiresAny);
            return all;
        }

        boolean open(Map<String, Integer> owned) {
            return requires.stream().allMatch(id -> owned.getOrDefault(id, 0) > 0) && (requiresAny.isEmpty() || requiresAny.stream().anyMatch(id -> owned.getOrDefault(id, 0) > 0));
        }
    }

    static final UpgradePlan EMPTY = new UpgradePlan(false, Map.of(), List.of());

    private final boolean tree;
    private final Map<String, Node> nodes;
    private final List<String> problems;

    private UpgradePlan(boolean tree, Map<String, Node> nodes, List<String> problems) {
        this.tree = tree;
        this.nodes = nodes;
        this.problems = problems;
    }

    boolean tree() { return tree; }
    Map<String, Node> nodes() { return nodes; }
    /** 무시한 설정에 대한 안내 */
    List<String> problems() { return problems; }

    // ------------------------------------------------------------ 최대 강화
    /** 마지막 항목(final)을 뺀 나머지를 모두 최대로 올렸는지 */
    boolean maxed(Map<String, Integer> owned) {
        return nodes.values().stream().filter(node -> !node.finale()).allMatch(node -> owned.getOrDefault(node.id(), 0) >= node.maxLevel());
    }

    /** 창에 보이는지. 마지막 항목은 최대 강화 뒤에 나타남 */
    boolean visible(Node node, Map<String, Integer> owned) { return !node.finale() || owned.getOrDefault(node.id(), 0) > 0 || maxed(owned); }

    /** 지금 올릴 수 있는 조건을 채웠는지 */
    boolean open(Node node, Map<String, Integer> owned) { return node.open(owned) && (!node.finale() || maxed(owned)); }

    // ------------------------------------------------------------ 읽기
    static UpgradePlan tree(ConfigurationSection s) {
        Map<String, Node> nodes = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        Map<Integer, String> slots = new LinkedHashMap<>();
        if (s != null) for (String id : s.getKeys(false)) {
            ConfigurationSection node = s.getConfigurationSection(id);
            if (node == null || !node.getBoolean("enabled", true)) continue;
            int slot = node.getInt("slot", -1);
            if (slot < 0 || slot > 53) problems.add(id + ": slot 은 0~53이어야 합니다");
            else if (slots.putIfAbsent(slot, id) != null) problems.add(id + ": " + slots.get(slot) + " 과(와) slot 이 같습니다");
            else nodes.put(id, node(id, slot, Math.max(1, node.getInt("max-level", 1)), new LinkedHashSet<>(node.getStringList("requires")), new LinkedHashSet<>(node.getStringList("requires-any")), node));
        }
        for (Node node : List.copyOf(nodes.values())) {
            for (String parent : node.parents()) if (!nodes.containsKey(parent)) problems.add(node.id() + ": 없는 항목이 조건에 있어 해금할 수 없습니다: " + parent);
        }
        // 처음부터 차례로 해금해도 닿을 수 없는 항목은 조건이 서로 물려 있는 것
        Map<String, Integer> reached = new LinkedHashMap<>();
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Node node : nodes.values()) if (!reached.containsKey(node.id()) && node.open(reached)) {
                reached.put(node.id(), 1);
                grew = true;
            }
        }
        for (Node node : nodes.values()) if (!reached.containsKey(node.id()) && nodes.keySet().containsAll(node.parents())) problems.add(node.id() + ": 해금 조건이 서로 물려 있습니다");
        return new UpgradePlan(true, nodes, problems);
    }

    /** 목록 순서가 단계. 뒤 단계의 효과는 앞 단계에 더해짐 */
    static UpgradePlan levels(ConfigurationSection s) {
        Map<String, Node> nodes = new LinkedHashMap<>();
        if (s == null) return new UpgradePlan(false, nodes, List.of());
        String before = null;
        for (String key : s.getKeys(false)) {
            ConfigurationSection level = s.getConfigurationSection(key);
            if (level == null) continue;
            nodes.put(key, node(key, -1, 1, before == null ? Set.of() : Set.of(before), Set.of(), level));
            before = key;
        }
        return new UpgradePlan(false, nodes, List.of());
    }

    private static Node node(String id, int slot, int max, Set<String> requires, Set<String> any, ConfigurationSection s) {
        List<Cost> costs = new ArrayList<>();
        for (Map<?, ?> cost : s.getMapList("cost")) {
            if (cost.get("levels") instanceof Number levels) costs.add(new Cost(null, null, true, levels.intValue()));
            else {
                int amount = cost.get("amount") instanceof Number number ? number.intValue() : 1;
                if (cost.get("item") instanceof String item) costs.add(new Cost(null, item, false, amount));
                else if (cost.get("material") instanceof String material) costs.add(new Cost(material, null, false, amount));
            }
        }
        Map<String, Double> numbers = new LinkedHashMap<>();
        Map<String, List<String>> lists = new LinkedHashMap<>();
        ConfigurationSection effects = s.getConfigurationSection("effects");
        if (effects != null) for (String key : effects.getKeys(false)) {
            if (effects.isList(key)) lists.put(key, effects.getStringList(key));
            else if (effects.get(key) instanceof Number number) numbers.put(key, number.doubleValue());
            else if (effects.isConfigurationSection(key)) { // gifts-per-hour: { enhance-stone: 1 }
                ConfigurationSection group = effects.getConfigurationSection(key);
                for (String item : group.getKeys(false)) numbers.put(key + "." + item, group.getDouble(item));
            }
        }
        return new Node(id, slot, max, Math.clamp(s.getDouble("chance", 100), 0, 100), Math.max(0, s.getDouble("cost-multiplier", 1)), requires, any, s.getBoolean("final", false), costs, numbers, lists, s);
    }

    // ------------------------------------------------------------ 효과
    /** 해금한 항목의 값을 모두 더함. 여러 단계인 항목은 단계만큼 곱함 */
    double number(Map<String, Integer> owned, String key) {
        double total = 0;
        for (Node node : nodes.values()) total += Math.min(owned.getOrDefault(node.id(), 0), node.maxLevel()) * node.numbers().getOrDefault(key, 0.0);
        return total;
    }

    List<String> list(Map<String, Integer> owned, String key) {
        List<String> out = new ArrayList<>();
        for (Node node : nodes.values()) if (owned.getOrDefault(node.id(), 0) > 0) out.addAll(node.lists().getOrDefault(key, List.of()));
        return out;
    }

    /** prefix로 시작하는 숫자 효과의 뒷부분. 예) gifts-per-hour. */
    Set<String> suffixes(String prefix) {
        Set<String> out = new HashSet<>();
        for (Node node : nodes.values()) for (String key : node.numbers().keySet()) if (key.startsWith(prefix)) out.add(key.substring(prefix.length()));
        return out;
    }

    /** 일반 방식에서 이미 올린 단계 */
    int reached(Map<String, Integer> owned) {
        int level = 0;
        for (Node node : nodes.values()) {
            if (owned.getOrDefault(node.id(), 0) < 1) break;
            level++;
        }
        return level;
    }

    // ------------------------------------------------------------ 연결선
    static final int NORTH = 1, EAST = 2, SOUTH = 4, WEST = 8, LIT = 16;

    /** @return 칸 → 그 칸에서 뻗는 방향. 위 항목을 해금한 연결이 하나라도 지나면 LIT */
    Map<Integer, Integer> links(Map<String, Integer> owned) {
        Map<Integer, Integer> links = new LinkedHashMap<>();
        for (Node node : nodes.values()) if (visible(node, owned)) for (String parent : node.parents()) {
            Node from = nodes.get(parent);
            if (from != null) route(links, from.slot(), node.slot(), owned.getOrDefault(parent, 0) > 0 ? LIT : 0);
        }
        return links;
    }

    /** 세로로 떨어져 있으면 자식 바로 앞줄까지 내려간 뒤 옆으로, 이웃한 줄이면 옆으로 먼저 */
    static void route(Map<Integer, Integer> links, int from, int to, int flag) {
        int column = from % 9, row = from / 9, endColumn = to % 9, endRow = to / 9;
        int turn = Math.abs(endRow - row) >= 2 ? endRow - Integer.signum(endRow - row) : row;
        while (row != turn) {
            step(links, column, row, 0, Integer.signum(turn - row), flag);
            row += Integer.signum(turn - row);
        }
        while (column != endColumn) {
            step(links, column, row, Integer.signum(endColumn - column), 0, flag);
            column += Integer.signum(endColumn - column);
        }
        while (row != endRow) {
            step(links, column, row, 0, Integer.signum(endRow - row), flag);
            row += Integer.signum(endRow - row);
        }
    }

    private static void step(Map<Integer, Integer> links, int column, int row, int dx, int dy, int flag) {
        links.merge(row * 9 + column, (dx > 0 ? EAST : dx < 0 ? WEST : dy > 0 ? SOUTH : NORTH) | flag, (a, b) -> a | b);
        links.merge((row + dy) * 9 + column + dx, (dx > 0 ? WEST : dx < 0 ? EAST : dy > 0 ? NORTH : SOUTH) | flag, (a, b) -> a | b);
    }
}
