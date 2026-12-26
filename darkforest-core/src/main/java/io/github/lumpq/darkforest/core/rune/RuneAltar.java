package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.rune.event.RuneUpgradedEvent;
import io.github.lumpq.darkforest.rune.event.RuneUpgradeEvent;
import io.github.lumpq.darkforest.rune.RuneUpgrade;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.gui.ConfigItem;
import io.github.lumpq.darkforest.core.cost.CostLines;
import io.github.lumpq.darkforest.core.cost.CostParser;
import io.github.lumpq.darkforest.core.cost.CostService;
import io.github.lumpq.darkforest.core.cost.CostSpec;
import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.cost.CostContext;
import io.github.lumpq.snowlib.event.SnowEvents;
import io.github.lumpq.snowlib.gui.GuiSession;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * 룬 강화 창입니다. 고른 룬은 강화하기 전까지 플레이어 인벤토리에 그대로 있습니다.
 * 리소스팩을 적용한 사람에게는 배경 그림을 차례로 바꿔 마법진이 움직이는 것처럼 보여 줍니다.
 */
public final class RuneAltar {
    /** 배경 그림의 수. gui/rune_altar0 부터 */
    static final int FRAMES = 8;
    private static final String ID = "darkforest-rune-altar";
    private static final String VIEW = "view";
    private static final String CHARGE = "_charge";
    private static final Set<String> TOKENS = Set.of("next", "costs");

    private static final class View {
        /** 고른 룬이나 룬을 새긴 무기가 있는 칸 */
        int slot = -1;
        ItemStack snapshot;
        int frame;
        /** 지금 보여 줄 그림: 평소에는 비어 있고, 힘이 모일 때 _charge, 결과가 나올 때 _<등급> 이나 _fail */
        String phase = "";
        int step;

        /** 강화하는 연출 중이라 아무것도 누를 수 없는지 */
        boolean busy() { return !phase.isEmpty(); }
    }

    /**
     * 강화 한 번에 필요한 것
     *
     * @param icons 비용마다의 모양. 아이템이 아닌 비용이면 null
     */
    private record Price(double chance, List<CostSpec> costs, List<ItemStack> icons) {}

    private final DarkforestImpl darkforest;
    private final RuneService runes;
    private RuneEngraver engraver;

    public RuneAltar(DarkforestImpl darkforest, RuneService runes) {
        this.darkforest = darkforest;
        this.runes = runes;
        SnowEvents.on(darkforest.plugin(), InventoryClickEvent.class, this::onInventoryClick);
    }

    /** 창에서 넘어갈 각인 창 */
    public void engraver(RuneEngraver value) { engraver = value; }

    public boolean enabled() { return runes.enabled() && config().getBoolean("enabled", true); }

    private ConfigurationSection config() { return runes.config().getConfigurationSection("upgrade"); }
    private ConfigurationSection menu() { return config().getConfigurationSection("menu"); }

    private SnowItem icon(Player player, String path, Var vars, Map<String, List<String>> blocks) {
        ConfigItem item = ConfigItem.parse(menu().getConfigurationSection(path), Material.GRAY_STAINED_GLASS_PANE, darkforest.plugin().getLogger(), false, "runes.yml");
        return item == null ? SnowItem.of(Material.GRAY_STAINED_GLASS_PANE).name(" ") : item.build(vars, blocks, TOKENS, darkforest.textures().visibleTo(player));
    }

    private SnowItem icon(Player player, String path) { return icon(player, path, Var.all(), Map.of()); }

    // ------------------------------------------------------------ 고른 룬과 비용
    /** 고른 것이 아직 같은 아이템이면 그 아이템 */
    private ItemStack source(Player player, View view) {
        ItemStack real = view.slot < 0 ? null : player.getInventory().getItem(view.slot);
        return real != null && real.isSimilar(view.snapshot) ? real : null;
    }

    private Rune rune(ItemStack item) {
        if (item == null) return null;
        Rune own = runes.runeOf(item);
        return own != null ? own : runes.engravedRune(item);
    }

    /** @return 다음 등급으로 올리는 값. 더 올릴 수 없으면 null */
    private Price price(Rune rune) {
        Rune next = rune.next();
        ConfigurationSection s = next == null ? null : config().getConfigurationSection("grades." + next.grade().key());
        if (s == null) return null;
        var items = darkforest.enhanceEngine().costs().items();
        String key = rune.element().kinds().stream().map(kind -> "costs-" + kind).filter(s::contains).findFirst().orElse("costs");
        List<CostSpec> costs = CostParser.entries(s, key, darkforest.plugin().getLogger(), items, false, "runes.yml upgrade." + next.grade().key(), darkforest.costs());
        List<ItemStack> icons = new ArrayList<>();
        for (Map<?, ?> raw : s.getMapList(key)) icons.add(raw.get("item") == null ? null : darkforest.items().create(String.valueOf(raw.get("item")), 1));
        return new Price(Math.clamp(s.getDouble("chance", 0), 0, 100), costs, icons);
    }

    /** @return 공개 API에 보여 줄 강화 조건. 더 올릴 수 없으면 null */
    RuneUpgrade upgrade(Rune rune) {
        Price price = price(rune);
        return price == null ? null : new RuneUpgrade(rune.next().view(), price.chance(), price.costs().stream().map(CostSpec::entry).toList());
    }

    private static CostContext context(Player player, ItemStack item, View view, Rune rune) {
        return new CostContext(player, item, view.slot, "rune", rune.grade().ordinal(), rune.grade().ordinal() + 1);
    }

    private boolean ready(Player player, View view, ItemStack item, Rune rune, Price price) {
        return CostService.missing(price.costs(), context(player, item, view, rune)).isEmpty();
    }

    // ------------------------------------------------------------ 배경
    /** @return 지금 그림의 제목. 배경을 볼 수 없는 사람이면 null */
    private String board(Player player, View view) {
        ConfigurationSection s = menu();
        if (!s.getBoolean("design.enable", true)) return null;
        return darkforest.textures().title(player, s.getString("design.name", "gui/rune_altar") + view.phase + view.frame, s.getInt("rows", 5), lit(player, view), Map.of(), s.getBoolean("design.show-title", true) ? s.getString("title", "") : "");
    }

    /** 준비된 재료 칸에는 빛나는 테두리 */
    private Map<Integer, String> lit(Player player, View view) {
        Map<Integer, String> out = new LinkedHashMap<>();
        if (!view.phase.isEmpty() && !view.phase.equals(CHARGE)) return out;
        ItemStack item = source(player, view);
        Rune rune = rune(item);
        Price price = rune == null ? null : price(rune);
        if (price == null) return out;
        List<Integer> slots = menu().getIntegerList("slots.costs");
        for (int i = 0; i < Math.min(slots.size(), price.costs().size()); i++) if (CostService.missing(List.of(price.costs().get(i)), context(player, item, view, rune)).isEmpty()) out.put(slots.get(i), "rune");
        return out;
    }

    private static boolean open(Player player, GuiSession session) { return player.getOpenInventory().getTopInventory().getHolder() == session; }

    private void animate(Player player, GuiSession session, View view) {
        Scheduler.runPlayerLater(darkforest.plugin(), player, () -> {
            if (!open(player, session)) return; // 창을 닫음
            if (!view.busy()) { // 강화하는 동안에는 연출 쪽에서 그림을 바꿈
                view.frame = (view.frame + 1) % FRAMES;
                show(player, session, view);
            }
            animate(player, session, view);
        }, Math.clamp(runes.config().getInt("animation.interval-ticks", 3), 1, 20));
    }

    private void show(Player player, GuiSession session, View view) {
        String board = board(player, view);
        if (board != null) session.title(board);
    }

    // ------------------------------------------------------------ 창
    /** @param back 돌아가기 버튼이 여는 창 */
    public void open(Player player, Consumer<Player> back) {
        ConfigurationSection s = menu();
        View view = new View();
        String board = board(player, view);
        boolean moving = board != null && runes.config().getBoolean("animation.enabled", true);
        SnowGui gui = SnowGui.of(darkforest.plugin(), board == null ? s.getString("title", "") : board).id(ID).rows(Math.clamp(s.getInt("rows", 5), 1, 6)).lockPlayerInventory().clickCooldown(3)
                .onOpen(session -> {
                    session.data().put(VIEW, view);
                    if (moving) Scheduler.runEntity(darkforest.plugin(), player, () -> animate(player, session, view));
                });
        if (board == null && s.getBoolean("filler.enabled", true)) fill(gui, view);
        gui.dynamic(s.getInt("slots.rune", 22), viewer -> {
            ItemStack item = source(viewer, view);
            return item == null ? icon(viewer, "rune-empty") : SnowItem.of(item.clone()).amount(1);
        }, click -> {
            if (view.busy()) return;
            if (view.slot >= 0) runes.sound(click.player(), "remove");
            view.slot = -1;
            refresh(click.player(), click.session(), view);
        });
        List<Integer> costs = s.getIntegerList("slots.costs");
        for (int i = 0; i < costs.size(); i++) {
            int at = i;
            gui.dynamic(costs.get(i), viewer -> cost(viewer, view, at), null);
        }
        gui.dynamic(s.getInt("button.slot", 40), viewer -> button(viewer, view), click -> upgrade(click.player(), click.session(), view));
        if (s.getBoolean("info.enabled", true)) gui.set(s.getInt("info.slot", 8), icon(player, "info"));
        if (s.getBoolean("back.enabled", true)) gui.set(s.getInt("back.slot", 0), icon(player, "back"), click -> Scheduler.runEntity(darkforest.plugin(), click.player(), () -> back.accept(click.player())));
        if (engraves()) gui.set(s.getInt("engrave.slot", 1), icon(player, "engrave"), click -> Scheduler.runEntity(darkforest.plugin(), click.player(), () -> engraver.open(click.player(), again -> open(again, back))));
        gui.open(player);
        runes.sound(player, "open");
    }

    private boolean engraves() { return engraver != null && engraver.enabled() && menu().getBoolean("engrave.enabled", true); }

    /** 필요한 개수와 가진 개수 */
    private List<String> need(String name, String amount, String unit, String have, boolean ok) {
        CostLines lines = darkforest.enhanceEngine().costs().lines().base();
        return menu().getStringList("cost-lore").stream().map(line -> Mini.mm(line, Var.mini("name", name), Var.text("amount", amount), Var.mini("unit", unit), Var.text("have", have), Var.mini("status", ok ? lines.statusOk() : lines.statusNo()))).toList();
    }

    private static SnowItem noted(ItemStack item, int amount, List<String> lines) {
        List<String> lore = new ArrayList<>(ItemUtil.lore(item.getItemMeta()));
        lore.addAll(lines);
        return SnowItem.of(item).amount(Math.clamp(amount, 1, 64)).lore(lore.toArray(String[]::new));
    }

    private SnowItem cost(Player player, View view, int at) {
        ItemStack item = source(player, view);
        Rune rune = rune(item);
        Price price = rune == null ? null : price(rune);
        if (price == null || at >= price.costs().size()) return icon(player, "cost-empty");
        CostSpec cost = price.costs().get(at);
        CostContext context = context(player, item, view, rune);
        List<String> lines = need(cost.name(), cost.entry().amountText(), cost.unit(), cost.entry().haveText(context), CostService.missing(List.of(cost), context).isEmpty());
        ItemStack icon = at < price.icons().size() && price.icons().get(at) != null ? price.icons().get(at) : icon(player, "cost-other").name(cost.name()).build();
        int amount = cost.entry().amountText().matches("\\d{1,2}") ? Integer.parseInt(cost.entry().amountText()) : 1;
        return noted(icon, amount, lines);
    }

    private SnowItem button(Player player, View view) {
        ItemStack item = source(player, view);
        Rune rune = rune(item);
        if (rune == null) return icon(player, "button.empty");
        Price price = price(rune);
        if (price == null) return icon(player, "button.max");
        List<String> costs = CostService.lines(price.costs(), context(player, item, view, rune), darkforest.enhanceEngine().costs().lines().base());
        return icon(player, "button.ready", Var.all(Var.mini("rune", runes.nameOf(rune)), Var.mini("next-grade", runes.gradeName(rune.next().grade())), Var.text("chance", RuneBook.number(price.chance()))), Map.of("next", runes.next(rune), "costs", costs));
    }

    /** 배경 그림을 볼 수 없는 사람의 빈칸. 강화할 때 색유리의 색이 바뀜 */
    private void fill(SnowGui gui, View view) {
        ConfigurationSection s = menu();
        for (int slot = 0; slot < Math.clamp(s.getInt("rows", 5), 1, 6) * 9; slot++) {
            int at = slot;
            gui.dynamic(slot, viewer -> { // 버튼과 재료 칸은 이 뒤에 다시 놓임
                Material glow = !view.busy() || (at + view.step) % 2 == 0 && view.phase.equals(CHARGE) ? null : Material.matchMaterial(s.getString("filler-glow." + view.phase.substring(1), ""));
                return glow == null ? icon(viewer, "filler") : SnowItem.of(glow).name(" ").hideTooltip();
            }, null);
        }
    }

    private void refresh(Player player, GuiSession session, View view) {
        session.refresh();
        show(player, session, view); // 준비된 칸의 빛을 바로 바꿈
    }

    /** 내 인벤토리의 룬이나 룬을 새긴 무기를 고름. 이동은 SnowGui가 막음 */
    private void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof GuiSession session) || !ID.equals(session.gui().id())) return;
        if (event.getRawSlot() < event.getView().getTopInventory().getSize() || !(event.getWhoClicked() instanceof Player player)) return;
        if (!(session.data().get(VIEW) instanceof View view) || view.busy() || ItemUtil.isEmpty(event.getCurrentItem())) return;
        Rune rune = rune(event.getCurrentItem());
        if (rune == null || price(rune) == null) {
            runes.notice().send(player, rune == null ? "not-rune" : "max-grade");
            runes.sound(player, "invalid");
            return;
        }
        view.slot = event.getSlot();
        view.snapshot = event.getCurrentItem().clone();
        runes.sound(player, "select");
        refresh(player, session, view);
    }

    // ------------------------------------------------------------ 강화
    private void upgrade(Player player, GuiSession session, View view) {
        if (view.busy() || view.slot < 0) return;
        ItemStack item = source(player, view);
        Rune rune = rune(item);
        Price price = rune == null ? null : price(rune);
        if (!enabled() || price == null || !ready(player, view, item, rune, price)) {
            refuse(player, session, view);
            return;
        }
        ConfigurationSection s = config().getConfigurationSection("effect");
        if (!s.getBoolean("enabled", true)) {
            finish(player, session, view);
            return;
        }
        view.phase = CHARGE;
        view.step = 0;
        runes.sound(player, "charge");
        session.refresh();
        charge(player, session, view, Math.clamp(s.getInt("charge-loops", 2), 1, 10) * FRAMES, Math.clamp(s.getInt("charge-interval-ticks", 2), 1, 20));
    }

    private void refuse(Player player, GuiSession session, View view) {
        view.phase = "";
        runes.notice().send(player, "not-enough");
        runes.sound(player, "invalid");
        refresh(player, session, view);
    }

    /** 힘이 모이는 동안에는 아무것도 쓰지 않으므로, 창을 닫으면 그대로 취소됨 */
    private void charge(Player player, GuiSession session, View view, int steps, int interval) {
        view.frame = view.step % FRAMES;
        show(player, session, view);
        if (view.step % 2 == 0) session.refresh();
        if (view.step++ >= steps) {
            finish(player, session, view);
            return;
        }
        Scheduler.runPlayerLater(darkforest.plugin(), player, () -> {
            if (open(player, session)) charge(player, session, view, steps, interval);
        }, interval);
    }

    /** 재료를 쓰고 결과를 정하는 순간. 뒤의 빛은 보여 주기만 하므로 도중에 창을 닫아도 달라지는 것이 없음 */
    private void finish(Player player, GuiSession session, View view) {
        ItemStack item = source(player, view); // 그사이 사라졌거나 바뀌었을 수 있음
        Rune rune = rune(item);
        Price price = rune == null ? null : price(rune);
        CostContext context = price == null ? null : context(player, item, view, rune);
        if (!enabled() || price == null || !ready(player, view, item, rune, price)) {
            refuse(player, session, view);
            return;
        }
        Rune next = rune.next();
        RuneUpgradeEvent pre = new RuneUpgradeEvent(player, item, rune.view(), next.view(), price.chance());
        Bukkit.getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            if (pre.getCancelMessage() != null) TextUtil.send(player, pre.getCancelMessage());
            view.phase = "";
            runes.sound(player, "invalid");
            refresh(player, session, view);
            return;
        }
        // 이벤트를 받은 플러그인이 인벤토리를 바꿨을 수 있음
        if (source(player, view) == null || !CostService.tryCharge(price.costs(), context)) {
            refuse(player, session, view);
            return;
        }
        boolean success = ThreadLocalRandom.current().nextDouble(100) < pre.getChance();
        Var vars = Var.all(Var.text("player", player.getName()), Var.mini("rune", runes.nameOf(success ? next : rune)), Var.mini("grade", runes.gradeName(success ? next.grade() : rune.grade())));
        if (success) {
            raise(player, view, rune, next);
            runes.notice().send(player, "upgraded", vars);
            runes.celebrate(player, next.grade());
            if (config().getStringList("broadcast-grades").stream().anyMatch(grade -> grade.equalsIgnoreCase(next.grade().key()))) runes.notice().send(Bukkit.getOnlinePlayers(), "broadcast", vars);
        } else {
            CostService.refund(price.costs(), context, config().getDouble("refund-on-fail", 0));
            ItemStack left = player.getInventory().getItem(view.slot);
            view.snapshot = left == null ? view.snapshot : left.clone();
            runes.notice().send(player, "failed", vars);
            runes.sound(player, "fail");
        }
        Bukkit.getPluginManager().callEvent(new RuneUpgradedEvent(player, rune.view(), next.view(), success));
        if (!config().getBoolean("effect.enabled", true)) {
            refresh(player, session, view);
            return;
        }
        view.phase = "_" + (success ? next.grade().key() : "fail");
        view.step = 0;
        session.refresh();
        reveal(player, session, view);
    }

    /** 고른 칸의 룬 하나를 다음 등급으로 바꿈 */
    private void raise(Player player, View view, Rune rune, Rune next) {
        ItemStack item = player.getInventory().getItem(view.slot);
        if (runes.idOf(item) == null) { // 무기에 새긴 룬
            ItemStack done = item.clone();
            runes.engrave(done, next);
            player.getInventory().setItem(view.slot, done);
        } else if (item.getAmount() <= 1) player.getInventory().setItem(view.slot, runes.create(next, 1));
        else { // 겹쳐 있던 나머지는 그대로 두고 새 칸에 넣음
            item.setAmount(item.getAmount() - 1);
            player.getInventory().setItem(view.slot, item);
            runes.give(player, next.id(), 1);
            view.slot = -1;
            ItemStack[] contents = player.getInventory().getStorageContents();
            for (int slot = 0; slot < contents.length && view.slot < 0; slot++) if (next.id().equals(runes.idOf(contents[slot]))) view.slot = slot;
        }
        if (view.slot >= 0) view.snapshot = player.getInventory().getItem(view.slot).clone();
    }

    private void reveal(Player player, GuiSession session, View view) {
        if (view.step >= FRAMES) {
            view.phase = "";
            view.frame = 0;
            refresh(player, session, view);
            return;
        }
        view.frame = view.step++;
        show(player, session, view);
        Scheduler.runPlayerLater(darkforest.plugin(), player, () -> {
            if (open(player, session)) reveal(player, session, view);
        }, Math.clamp(config().getInt("effect.reveal-interval-ticks", 3), 1, 20));
    }
}
