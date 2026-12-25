package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.gui.ConfigItem;
import io.github.lumpq.darkforest.core.common.gui.MenuWindow;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** 파일런 강화 창. 트리 방식은 항목을 선으로 잇고, 일반 방식은 버튼 하나와 진행 막대를 보여 줍니다. */
final class UpgradeMenu {
    private static final Set<String> TOKENS = Set.of("costs", "effects", "requires", "total");

    private final DarkforestImpl darkforest;
    private final PylonService pylons;
    private final MenuWindow window;
    /** 창을 다시 쓸 수 있는지 확인하고 가문을 돌려줌. 쓸 수 없으면 null */
    private final Function<Player, Function<PylonData, FamilyData>> access;
    private final BiConsumer<Player, PylonData> back;
    private final BiConsumer<Player, Runnable> later;

    UpgradeMenu(DarkforestImpl darkforest, PylonService pylons, MenuWindow window, Function<Player, Function<PylonData, FamilyData>> access, BiConsumer<Player, PylonData> back, BiConsumer<Player, Runnable> later) {
        this.darkforest = darkforest;
        this.pylons = pylons;
        this.window = window;
        this.access = access;
        this.back = back;
        this.later = later;
    }

    private UpgradeService upgrades() { return pylons.upgrades(); }

    void open(Player player, PylonData pylon) {
        FamilyData family = access.apply(player).apply(pylon);
        if (family == null) return;
        if (upgrades().plan().nodes().isEmpty()) {
            pylons.notice().send(player, "upgrade-empty");
            return;
        }
        if (upgrades().plan().tree()) tree(player, pylon, family);
        else level(player, pylon, family);
    }

    private ConfigurationSection menu(String name) { return pylons.config().getConfigurationSection("pylon-menu.upgrade." + name); }

    private SnowItem icon(Player player, ConfigurationSection look, Var vars, Map<String, List<String>> blocks) {
        ConfigItem item = ConfigItem.parse(look, Material.NETHER_STAR, darkforest.plugin().getLogger(), false, "pylon.yml");
        return item == null ? SnowItem.of(Material.NETHER_STAR).name(" ") : item.build(vars, blocks, TOKENS, darkforest.textures().visibleTo(player));
    }

    private void backButton(SnowGui gui, Player player, ConfigurationSection s, PylonData pylon) {
        ConfigurationSection button = s.getConfigurationSection("back");
        if (button == null || !button.getBoolean("enabled", true)) return;
        gui.set(button.getInt("slot", 0), window.icon(player, button, Var.all()), click -> later.accept(click.player(), () -> back.accept(click.player(), pylon)));
    }

    private static int backSlot(ConfigurationSection s) { return s.getBoolean("back.enabled", s.isConfigurationSection("back")) ? s.getInt("back.slot", 0) : -1; }

    private void buy(Player player, PylonData pylon, UpgradePlan.Node node) {
        FamilyData family = access.apply(player).apply(pylon);
        if (family == null) return;
        if (pylons.config().getBoolean("pylon.upgrade.leader-only", true) && !family.isLeader(pylons.nameOf(player))) {
            pylons.notice().send(player, "leader-only");
            return;
        }
        if (upgrades().plan().nodes().get(node.id()) != node) { // 창을 연 사이에 설정이 바뀜
            later.accept(player, () -> open(player, pylon));
            return;
        }
        upgrades().upgrade(player, pylon, family, node);
        later.accept(player, () -> open(player, pylon)); // 선과 테두리를 새 상태로 다시 그림
    }

    private Var vars(UpgradePlan.Node node, int level, FamilyData family) {
        return Var.all(Var.text("level", level), Var.text("max", node.maxLevel()), Var.text("chance", node.chance() == Math.rint(node.chance()) ? String.valueOf((long) node.chance()) : String.valueOf(node.chance())),
                Var.text("family", family.familyName()));
    }

    // ------------------------------------------------------------ 트리
    private void tree(Player player, PylonData pylon, FamilyData family) {
        ConfigurationSection s = menu("tree");
        UpgradePlan plan = upgrades().plan();
        Map<String, Integer> owned = upgrades().owned(pylon);
        int size = Math.clamp(s.getInt("rows", 6), 1, 6) * 9;
        Map<Integer, String> frames = new LinkedHashMap<>();
        if (backSlot(s) >= 0) frames.put(backSlot(s), "button");
        for (UpgradePlan.Node node : plan.nodes().values()) {
            if (node.slot() < size && plan.visible(node, owned)) frames.put(node.slot(), switch (upgrades().status(node, owned)) {
                case DONE -> "gold";
                case AVAILABLE -> "button";
                case LOCKED -> "locked";
            });
        }
        Map<Integer, Integer> links = plan.links(owned);
        SnowGui gui = PylonMenus.clicks(pylons, window.open(player, s, Var.text("family", family.familyName()), frames, links), s);
        if (!darkforest.textures().visibleTo(player)) links.forEach((slot, mask) -> { // 선을 그릴 수 없으면 색유리로 표시
            if (slot < size && !frames.containsKey(slot)) gui.set(slot, window.icon(player, s.getConfigurationSection((mask & UpgradePlan.LIT) != 0 ? "link-lit" : "link"), Var.all()));
        });
        backButton(gui, player, s, pylon);
        for (UpgradePlan.Node node : plan.nodes().values()) {
            if (node.slot() >= size || !plan.visible(node, owned)) continue;
            int level = Math.min(owned.getOrDefault(node.id(), 0), node.maxLevel());
            UpgradeService.Status status = upgrades().status(node, owned);
            gui.dynamic(node.slot(), viewer -> node(viewer, s, node, status, level, owned, family), click -> buy(click.player(), pylon, node));
        }
        gui.open(player);
    }

    private SnowItem node(Player player, ConfigurationSection s, UpgradePlan.Node node, UpgradeService.Status status, int level, Map<String, Integer> owned, FamilyData family) {
        ConfigurationSection style = s.getConfigurationSection(status.name().toLowerCase(java.util.Locale.ROOT));
        Var vars = Var.all(vars(node, level, family), Var.mini("name", node.look().getString("name", node.id())));
        ConfigItem look = ConfigItem.parse(node.look(), Material.NETHER_STAR, darkforest.plugin().getLogger(), false, "pylon.yml");
        ConfigItem shape = ConfigItem.parse(style, look == null ? Material.NETHER_STAR : look.material(), darkforest.plugin().getLogger(), false, "pylon.yml");
        // 이름과 설명의 틀은 상태에서, 그림은 상태에 정해 두지 않았으면 항목에서
        boolean own = style == null || !style.contains("material");
        List<String> description = node.look().getStringList("lore");
        ConfigItem merged = new ConfigItem(own ? look.material() : shape.material(), shape.name(), shape.lore(), false, own ? look.texture() : shape.texture());
        SnowItem item = merged.build(vars, Map.of("description", description, "costs", status == UpgradeService.Status.DONE ? List.of() : upgrades().costLines(player, node.costAt(level + 1)),
                "effects", upgrades().effectLines(node.numbers(), node.lists()), "requires", upgrades().requirementLines(node, owned)), TOKENS, darkforest.textures().visibleTo(player));
        if (status == UpgradeService.Status.DONE) item.glint(true);
        return item.hideAll();
    }

    // ------------------------------------------------------------ 일반
    private void level(Player player, PylonData pylon, FamilyData family) {
        ConfigurationSection s = menu("level");
        UpgradePlan plan = upgrades().plan();
        Map<String, Integer> owned = upgrades().owned(pylon);
        int reached = plan.reached(owned);
        List<UpgradePlan.Node> levels = plan.nodes().values().stream().filter(node -> plan.visible(node, owned)).toList();
        int max = levels.size();
        UpgradePlan.Node next = upgrades().next(owned);
        int size = Math.clamp(s.getInt("rows", 3), 1, 6) * 9;
        Map<Integer, String> frames = new LinkedHashMap<>();
        if (backSlot(s) >= 0) frames.put(backSlot(s), "button");
        int slot = s.getInt("upgrade-slot", 13);
        frames.put(slot, next == null ? "gold" : "button");
        // 단계가 막대보다 많거나 적으면 비율로 채움
        List<Integer> bar = s.getIntegerList("progress-slots").stream().filter(at -> at >= 0 && at < size).toList();
        int filled = max == 0 ? 0 : max <= bar.size() ? reached : reached * bar.size() / max;
        int shown = Math.min(max, bar.size());
        int start = (bar.size() - shown) / 2; // 가운데 정렬
        for (int i = 0; i < shown; i++) frames.put(bar.get(start + i), i < filled ? "gold" : "locked");
        SnowGui gui = PylonMenus.clicks(pylons, window.open(player, s, Var.all(Var.text("family", family.familyName()), Var.text("level", reached), Var.text("max", max)), frames, Map.of()), s);
        backButton(gui, player, s, pylon);

        for (int i = 0; i < shown; i++) {
            boolean lit = i < filled;
            gui.set(bar.get(start + i), window.icon(player, s.getConfigurationSection(lit ? "progress-on" : "progress-off"), Var.all(Var.text("level", i + 1),
                    Var.mini("name", max <= bar.size() ? levels.get(i).look().getString("name", levels.get(i).id()) : ""))));
        }
        Var base = Var.all(Var.text("level", reached), Var.text("next", reached + 1), Var.text("max", max));
        gui.dynamic(slot, viewer -> next == null ? icon(viewer, s.getConfigurationSection("done"), base, Map.of("total", upgrades().totalLines(owned)))
                : icon(viewer, s.getConfigurationSection("ready"), Var.all(base, vars(next, 0, family), Var.mini("name", next.look().getString("name", next.id()))),
                Map.of("costs", upgrades().costLines(viewer, next.costAt(1)), "effects", upgrades().effectLines(next.numbers(), next.lists()), "total", upgrades().totalLines(owned))),
                click -> { if (next != null) buy(click.player(), pylon, next); });
        gui.open(player);
    }
}
