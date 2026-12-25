package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Names;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.pylon.PylonFeature;
import io.github.lumpq.darkforest.pylon.event.PylonUpgradeEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** 파일런 강화의 해금 상태, 비용, 효과. 기본으로 꺼져 있으며 꺼져 있는 동안에는 해금한 효과도 적용하지 않습니다. */
public final class UpgradeService {
    enum Status { LOCKED, AVAILABLE, DONE }

    private final DarkforestImpl darkforest;
    private final PylonService pylons;
    private volatile UpgradePlan plan = UpgradePlan.EMPTY;
    /** 시간마다 쌓이는 선물의 소수점 아래 부분 */
    private final Map<String, Double> pending = new ConcurrentHashMap<>();
    private long lastIncome = System.currentTimeMillis();

    UpgradeService(DarkforestImpl darkforest, PylonService pylons) {
        this.darkforest = darkforest;
        this.pylons = pylons;
    }

    void reload() {
        ConfigurationSection s = pylons.config().getConfigurationSection("pylon.upgrade");
        if (!pylons.feature(PylonFeature.UPGRADE) || s == null) {
            plan = UpgradePlan.EMPTY;
            return;
        }
        plan = s.getString("mode", "tree").equalsIgnoreCase("level") ? UpgradePlan.levels(s.getConfigurationSection("levels")) : UpgradePlan.tree(s.getConfigurationSection("tree"));
        for (String problem : plan.problems()) darkforest.plugin().getLogger().warning("[pylon.yml] pylon.upgrade.tree." + problem);
    }

    UpgradePlan plan() { return plan; }

    // ------------------------------------------------------------ 상태
    private boolean perPylon() { return pylons.config().getString("pylon.upgrade.scope", "family").equalsIgnoreCase("pylon"); }
    private static String familyKey(String family) { return "family:" + PylonService.key(family); }
    private static String pylonKey(PylonData pylon) { return "pylon:" + pylon.id; }

    /** 항목 ID → 해금한 단계 */
    Map<String, Integer> owned(PylonData pylon) { return owned(perPylon() ? pylonKey(pylon) : familyKey(pylon.family)); }

    private Map<String, Integer> owned(String key) {
        synchronized (pylons.state()) {
            return Map.copyOf(pylons.state().upgrades.getOrDefault(key, Map.of()));
        }
    }

    void forget(PylonData pylon) {
        synchronized (pylons.state()) {
            pylons.state().upgrades.remove(pylonKey(pylon));
        }
    }

    void forget(String family) {
        synchronized (pylons.state()) {
            pylons.state().upgrades.remove(familyKey(family));
        }
    }

    // ------------------------------------------------------------ 효과
    /** 이 파일런에 적용되는 값 */
    double number(PylonData pylon, String key) { return plan.nodes().isEmpty() ? 0 : plan.number(owned(pylon), key); }

    /** 가문 전체에 적용되는 값. 파일런마다 강화하면 활성화된 파일런 중 가장 큰 값 */
    public double number(String family, String key) {
        if (plan.nodes().isEmpty()) return 0;
        if (!perPylon()) return plan.number(owned(familyKey(family)), key);
        return pylons.of(family).stream().filter(PylonData::active).mapToDouble(pylon -> number(pylon, key)).max().orElse(0);
    }

    List<String> list(String family, String key) {
        if (plan.nodes().isEmpty()) return List.of();
        if (!perPylon()) return plan.list(owned(familyKey(family)), key);
        List<String> out = new ArrayList<>();
        for (PylonData pylon : pylons.of(family)) if (pylon.active()) out.addAll(plan.list(owned(pylon), key));
        return out;
    }

    /** key는 할인율(%) 효과. 최대 90% */
    int discounted(String family, String key, int cost) {
        double percent = Math.clamp(number(family, key), 0, 90);
        return percent <= 0 || cost <= 0 ? cost : Math.max(1, (int) Math.ceil(cost * (100 - percent) / 100 - 1e-9));
    }

    /** gifts-per-hour 효과만큼 선물보관함에 넣음. 파일런 검사 주기마다 호출 */
    void income(boolean paused) {
        long now = System.currentTimeMillis();
        double hours = Math.min(now - lastIncome, 60_000) / 3_600_000d;
        lastIncome = now;
        if (paused) return;
        for (String item : plan.suffixes("gifts-per-hour.")) {
            for (String family : pylons.all().stream().filter(PylonData::active).map(pylon -> pylon.family).distinct().toList()) {
                double amount = number(family, "gifts-per-hour." + item) * hours;
                if (amount <= 0 || !pylons.gifts().stores(item)) continue;
                double total = pending.merge(PylonService.key(family) + ":" + item, amount, Double::sum);
                if (total < 1) continue;
                pending.put(PylonService.key(family) + ":" + item, total - (int) total);
                pylons.gifts().add(family, item.replace('_', '-'), (int) total);
            }
        }
    }

    // ------------------------------------------------------------ 해금
    Status status(UpgradePlan.Node node, Map<String, Integer> owned) {
        return owned.getOrDefault(node.id(), 0) >= node.maxLevel() ? Status.DONE : plan.open(node, owned) ? Status.AVAILABLE : Status.LOCKED;
    }

    /** 일반 방식의 다음 단계. 모두 올렸으면 null */
    UpgradePlan.Node next(Map<String, Integer> owned) {
        return plan.nodes().values().stream().filter(node -> plan.visible(node, owned) && owned.getOrDefault(node.id(), 0) < 1).findFirst().orElse(null);
    }

    private int have(Player player, UpgradePlan.Cost cost) {
        if (cost.levels()) return player.getLevel();
        if (cost.item() != null) return darkforest.items().count(player, cost.item());
        Material material = Material.matchMaterial(cost.material());
        return material == null ? 0 : Payment.count(player, material, pylons.config().getBoolean("pylon.upgrade.accept-blocks", true));
    }

    /** 비용을 모두 낼 수 있을 때만 냄 */
    private boolean pay(Player player, List<UpgradePlan.Cost> costs) {
        Map<String, Integer> needed = new HashMap<>(); // 같은 재료를 나눠 적은 경우까지 합쳐서 확인
        for (UpgradePlan.Cost cost : costs) if (have(player, cost) < needed.merge(cost.levels() + "|" + cost.item() + "|" + cost.material(), cost.amount(), Integer::sum)) return false;
        for (UpgradePlan.Cost cost : costs) {
            if (cost.amount() <= 0) continue;
            if (cost.levels()) player.setLevel(player.getLevel() - cost.amount());
            else if (cost.item() != null) darkforest.items().take(player, cost.item(), cost.amount());
            else Payment.take(player, Material.matchMaterial(cost.material()), cost.amount(), pylons.config().getBoolean("pylon.upgrade.accept-blocks", true));
        }
        return true;
    }

    /** @return 단계가 올랐으면 true */
    boolean upgrade(Player player, PylonData pylon, FamilyData family, UpgradePlan.Node node) {
        String key = perPylon() ? pylonKey(pylon) : familyKey(pylon.family);
        Map<String, Integer> owned = owned(key);
        int level = owned.getOrDefault(node.id(), 0) + 1;
        String name = Mini.plain(node.look().getString("name", node.id()));
        switch (status(node, owned)) {
            case DONE -> { return false; }
            case LOCKED -> {
                pylons.notice().send(player, "upgrade-locked", Var.text("name", name));
                return false;
            }
            default -> { }
        }
        PylonUpgradeEvent event = new PylonUpgradeEvent(player, PylonService.view(pylon), node.id(), level);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return false;
        synchronized (pylons.state()) { // 두 사람이 동시에 눌러도 한 번만 받음
            Map<String, Integer> current = pylons.state().upgrades.computeIfAbsent(key, ignored -> new HashMap<>());
            if (current.getOrDefault(node.id(), 0) != level - 1) return false;
            if (!pay(player, node.costAt(level))) {
                pylons.notice().send(player, "upgrade-cost");
                return false;
            }
            if (ThreadLocalRandom.current().nextDouble(100) >= node.chance()) {
                pylons.notice().send(player, "upgrade-failed", Var.text("name", name));
                return false;
            }
            current.put(node.id(), level);
        }
        pylons.save();
        if (node.numbers().containsKey("storage-rows") || node.numbers().containsKey("storage-pages")) pylons.storage().reload();
        Var[] vars = {Var.text("player", pylons.nameOf(player)), Var.text("name", name), Var.text("level", level), Var.text("family", family.familyName())};
        pylons.alert(family, "upgraded", vars);
        // 방금 최대 강화를 마쳐 마지막 항목이 나타남
        if (!node.finale() && plan.nodes().values().stream().anyMatch(UpgradePlan.Node::finale) && plan.maxed(owned(key))) pylons.alert(family, "upgrade-final", vars);
        pylons.record(family.familyName(), "upgraded", pylons.nameOf(player) + " - " + name, "", pylon.coordinates());
        return true;
    }

    // ------------------------------------------------------------ 표시
    private String template(String path, String fallback) { return pylons.config().getString("pylon-menu.upgrade." + path, fallback); }

    List<String> costLines(Player player, List<UpgradePlan.Cost> costs) {
        List<String> out = new ArrayList<>();
        for (UpgradePlan.Cost cost : costs) {
            int have = have(player, cost);
            ItemStack sample = cost.item() == null ? null : darkforest.items().create(cost.item(), 1);
            Material material = cost.material() == null ? null : Material.matchMaterial(cost.material());
            String name = cost.levels() ? "레벨" : sample != null ? TextUtil.effectiveName(sample) : material != null ? Names.material(material) : String.valueOf(cost.item() == null ? cost.material() : cost.item());
            out.add(Mini.mm(template(have >= cost.amount() ? "cost-line" : "cost-line-missing", "<gray>- <name> <white><amount> <dark_gray>(보유 <have>)"),
                    Var.mini("name", name), Var.text("amount", cost.amount()), Var.text("have", have)));
        }
        return out;
    }

    List<String> effectLines(Map<String, Double> numbers, Map<String, List<String>> lists) {
        List<String> out = new ArrayList<>();
        numbers.forEach((key, value) -> {
            if (value == 0) return;
            String group = key.contains(".") ? key.substring(0, key.indexOf('.')) : key;
            ItemStack sample = key.equals(group) ? null : darkforest.items().create(key.substring(group.length() + 1), 1);
            out.add(Mini.mm(template("effect-names." + group, "<gray>" + group + " <green>+<value>"), Var.text("value", value == Math.rint(value) ? String.valueOf((long) (double) value) : String.valueOf(value)),
                    Var.mini("item", sample == null ? key : TextUtil.effectiveName(sample))));
        });
        lists.forEach((key, entries) -> {
            if (!entries.isEmpty()) out.add(Mini.mm(template("effect-names." + key, "<gray>" + key + " <green><value>"), Var.mini("value", String.join(", ", entries.stream().map(this::effectName).toList()))));
        });
        return out;
    }

    private String effectName(String entry) {
        String[] part = entry.trim().toLowerCase(Locale.ROOT).split(":");
        return Names.effect(part[0].replace(' ', '_')) + (part.length > 1 ? " " + part[1] : "");
    }

    List<String> requirementLines(UpgradePlan.Node node, Map<String, Integer> owned) {
        List<String> out = new ArrayList<>();
        for (String id : node.parents()) {
            UpgradePlan.Node parent = plan.nodes().get(id);
            String name = parent == null ? id : Mini.plain(parent.look().getString("name", id));
            out.add(Mini.mm(template(owned.getOrDefault(id, 0) > 0 ? "require-line-done" : "require-line", "<gray>- <name>"), Var.text("name", name)));
        }
        return out;
    }

    /** 지금까지 해금한 효과의 합 */
    List<String> totalLines(Map<String, Integer> owned) {
        Map<String, Double> numbers = new java.util.LinkedHashMap<>();
        Map<String, List<String>> lists = new java.util.LinkedHashMap<>();
        for (UpgradePlan.Node node : plan.nodes().values()) {
            int level = Math.min(owned.getOrDefault(node.id(), 0), node.maxLevel());
            if (level < 1) continue;
            node.numbers().forEach((key, value) -> numbers.merge(key, value * level, Double::sum));
            node.lists().forEach((key, value) -> lists.computeIfAbsent(key, ignored -> new ArrayList<>()).addAll(value));
        }
        return effectLines(numbers, lists);
    }
}
