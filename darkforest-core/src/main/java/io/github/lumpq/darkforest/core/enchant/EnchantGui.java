package io.github.lumpq.darkforest.core.enchant;

import io.github.lumpq.darkforest.core.common.Feedback;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Common;
import io.github.lumpq.darkforest.core.common.gui.ConfigItem;
import io.github.lumpq.darkforest.core.cost.CostService;
import io.github.lumpq.darkforest.core.cost.CostSpec;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.cost.CostContext;
import io.github.lumpq.darkforest.enchant.AppliedEnchantment;
import io.github.lumpq.darkforest.enchant.EnchantRollResult;
import io.github.lumpq.darkforest.enchant.LockedEnchantment;
import io.github.lumpq.darkforest.enchant.event.EnchantLockEvent;
import io.github.lumpq.darkforest.enchant.event.EnchantLockedEvent;
import io.github.lumpq.darkforest.enchant.event.EnchantRollEvent;
import io.github.lumpq.darkforest.enchant.event.EnchantRolledEvent;
import io.github.lumpq.snowlib.event.SnowEvents;
import io.github.lumpq.snowlib.gui.GuiSession;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.GuiTexture;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

/** 인챈트 테이블을 대체하는 랜덤 인챈트 창과 인챈트 고정 창입니다. */
public final class EnchantGui {
    private static final Set<String> TOKENS = Set.of("enchants", "costs");
    private static final String MAIN = "darkforest-enchant";
    private static final String VIEW = "view";

    /** 두 창이 함께 쓰는 선택 상태 */
    private static final class View {
        final Location block;
        final boolean textured;
        int slot = -1;
        ItemStack snapshot;

        View(Location block, boolean textured) {
            this.block = block;
            this.textured = textured;
        }
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final EnchantEngine enchant;

    public EnchantGui(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.enchant = darkforest.enchantEngine();
    }

    public void register() {
        SnowEvents.on(plugin, InventoryOpenEvent.class).ignoreCancelled().handle(this::onTable);
        SnowEvents.on(plugin, InventoryClickEvent.class, this::onInventoryClick);
    }

    // ------------------------------------------------------------ 열기 / 접근 제한
    private boolean isDenied(Player p) {
        if (!darkforest.enchant().isActive()) return true;
        EnchantConfig.Gui g = enchant.config().gui();
        if (!g.permission().isEmpty() && !p.hasPermission(g.permission())) return true;
        return !enchant.config().restrictions().allows(p.getWorld().getName());
    }

    /** 제한에 걸리면 안내 메시지를 보냄 */
    public void open(Player p) {
        if (!darkforest.enchant().isActive()) enchant.send(p, "disabled", empty(p), 0);
        else if (isDenied(p)) enchant.send(p, "gui-denied", empty(p), 0);
        else openMain(p, new View(null, darkforest.textures().visibleTo(p)));
    }

    private void onTable(InventoryOpenEvent e) {
        if (e.getInventory().getType() != InventoryType.ENCHANTING || !(e.getPlayer() instanceof Player player)) return;
        if (!enchant.config().gui().openOnTable() || isDenied(player)) return;
        e.setCancelled(true);
        View view = new View(e.getInventory().getLocation(), darkforest.textures().visibleTo(player));
        Scheduler.runEntity(plugin, player, () -> openMain(player, view));
    }

    private Var empty(Player p) { return enchant.placeholders(p, null, null); }

    /** 선택한 원본이 아직 같은 아이템이면 그 아이템, 아니면 null */
    private ItemStack source(Player p, View view) {
        if (view.slot < 0) return null;
        ItemStack real = p.getInventory().getItem(view.slot);
        return real != null && real.isSimilar(view.snapshot) && enchant.isEnchantable(real) ? real : null;
    }

    private static void commit(Player p, View view, ItemStack item) {
        p.getInventory().setItem(view.slot, item);
        view.snapshot = item.clone();
    }

    private static CostContext context(Player p, ItemStack item, View view) {
        return new CostContext(p, item, view.slot, item.getType().name(), 0, 0);
    }

    /** 배경 이미지가 있으면 적용하고, 없으면 유리판으로 채움 */
    private SnowGui base(Player p, String title, int rows, EnchantConfig.Design design, String textureName, ConfigItem filler, View view) {
        GuiTexture texture = design.enable() ? darkforest.textures().gui(p, textureName) : null;
        SnowGui gui = SnowGui.of(plugin, texture == null ? title : design.showTitle() ? darkforest.textures().heading(textureName, title) : "").rows(rows).lockPlayerInventory()
                .onOpen(session -> session.data().put(VIEW, view));
        if (texture != null) gui.texture(texture);
        else if (filler != null) gui.fill(filler.build(empty(p), Map.of(), TOKENS, view.textured));
        return gui;
    }

    // ------------------------------------------------------------ 메인 창
    private void openMain(Player p, View view) {
        EnchantConfig.Gui g = enchant.config().gui();
        enchant.refreshInventory(p);
        boolean fits = g.rows() == g.design().rows();
        EnchantConfig.Design design = fits ? g.design() : g.design().disabled();
        SnowGui gui = base(p, g.title(), g.rows(), design, design.name(), g.filler(), view).id(MAIN).clickCooldown(g.clickCooldown());
        if (!design.enable() || !view.textured) {
            for (EnchantConfig.Deco d : g.decorations()) gui.set(d.slots(), d.item().build(empty(p), Map.of(), TOKENS, view.textured), null);
        }
        gui.dynamic(g.targetSlot(), viewer -> target(viewer, view), click -> {
            if (g.targetClickRoll()) roll(click.player(), view, click.session());
        });
        if (g.roll().enabled()) {
            gui.dynamic(g.roll().slot(), viewer -> {
                ItemStack real = source(viewer, view);
                boolean ready = real != null && enchant.freeSlots(enchant.state(real)) > 0;
                return panel(viewer, view, real, real == null ? g.roll().empty() : ready ? g.roll().ready() : g.roll().blocked());
            }, click -> {
                if (g.roll().click()) roll(click.player(), view, click.session());
            });
        }
        if (g.settings().enabled()) {
            gui.dynamic(g.settings().slot(), viewer -> {
                ItemStack real = source(viewer, view);
                boolean ready = real != null && enchant.config().lock().enabled() && !real.getEnchantments().isEmpty();
                return panel(viewer, view, real, real == null ? g.settings().empty() : ready ? g.settings().ready() : g.settings().blocked());
            }, click -> {
                if (view.slot >= 0) Scheduler.runEntity(plugin, click.player(), () -> openLock(click.player(), view));
            });
        }
        gui.open(p);
    }

    /** 내 인벤토리 클릭: 인챈트할 아이템 선택 */
    private void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof GuiSession session) || !MAIN.equals(session.gui().id())) return;
        if (e.getRawSlot() < e.getView().getTopInventory().getSize() || !(e.getWhoClicked() instanceof Player p)) return;
        if (!(session.data().get(VIEW) instanceof View view)) return;
        ItemStack clicked = e.getCurrentItem();
        if (ItemUtil.isEmpty(clicked)) return;
        if (!enchant.isEnchantable(clicked)) {
            enchant.send(p, "not-enchantable", enchant.placeholders(p, clicked, null), 0);
            enchant.play(p, "invalid");
            return;
        }
        view.slot = e.getSlot();
        view.snapshot = clicked.clone();
        session.refresh();
        enchant.play(p, "select");
    }

    private Var details(Player p, ItemStack real, EnchantEngine.State state) {
        return enchant.placeholders(p, real, state, Var.text("growth", Common.fmt(enchant.growthChance(real, state))),
                Var.text("free", enchant.freeSlots(state)));
    }

    private Map<String, List<String>> blocks(Player p, ItemStack real, EnchantEngine.State state, View view) {
        return Map.of("enchants", enchant.enchantLines(real, state), "costs", CostService.lines(
                enchant.costs().rollCosts(enchant.vars(real, state, 0)), context(p, real, view), enchant.costs().lines()));
    }

    private SnowItem panel(Player p, View view, ItemStack real, ConfigItem item) {
        if (item == null) return SnowItem.of(Material.AIR);
        if (real == null) return item.build(empty(p), Map.of(), TOKENS, view.textured);
        EnchantEngine.State state = enchant.state(real);
        return item.build(details(p, real, state), blocks(p, real, state, view), TOKENS, view.textured);
    }

    /** 가운데 칸에는 항상 "원본의 복제본 + 안내 lore" 만 표시 (원본에는 아무것도 쓰지 않음) */
    private SnowItem target(Player p, View view) {
        EnchantConfig.Gui g = enchant.config().gui();
        ItemStack real = source(p, view);
        if (real == null) return panel(p, view, null, g.targetEmpty());
        EnchantEngine.State state = enchant.state(real);
        EnchantConfig.TargetInfo info = g.targetInfo();
        boolean blocked = enchant.freeSlots(state) <= 0 && !info.blockedLines().isEmpty();
        return withInfo(real, info, ConfigItem.expand(enchant.slotLines(blocked ? info.blockedLines() : info.lines()),
                details(p, real, state), blocks(p, real, state, view), TOKENS));
    }

    private static SnowItem withInfo(ItemStack item, EnchantConfig.TargetInfo info, List<String> lines) {
        SnowItem copy = SnowItem.of(item);
        return !info.enabled() || lines.isEmpty() ? copy
                : copy.lore(ConfigItem.attach(ItemUtil.lore(item.getItemMeta()), lines, info.top(), info.separator()).toArray(String[]::new));
    }

    private void roll(Player p, View view, GuiSession session) {
        if (view.slot < 0 || !darkforest.enchant().isActive()) return;
        ItemStack real = source(p, view);
        if (real == null) {
            enchant.send(p, "source-missing", empty(p), 0);
            view.slot = -1;
            session.refresh();
            return;
        }
        EnchantEngine.State state = enchant.state(real);
        if (enchant.freeSlots(state) <= 0) {
            enchant.send(p, "roll-all-locked", enchant.placeholders(p, real, state), 0);
            enchant.play(p, "invalid");
            return;
        }
        EnchantRollEvent pre = new EnchantRollEvent(p, real, state.capacity(), state.rolls());
        Bukkit.getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            if (pre.getCancelMessage() != null) TextUtil.send(p, pre.getCancelMessage());
            return;
        }

        // 복사본에 먼저 굴려 보고(후보가 없으면 비용을 받지 않음), 비용을 낸 뒤에만 실제 아이템에 반영
        ItemStack work = real.clone();
        EnchantRollResult result = enchant.roll(work);
        if (result.added().isEmpty() && result.curses().isEmpty()) {
            enchant.send(p, "roll-no-candidates", enchant.placeholders(p, real, state), 0);
            enchant.play(p, "invalid");
            return;
        }
        if (!charge(p, real, view, enchant.costs().rollCosts(enchant.vars(real, state, 0)), state)) {
            session.refresh();
            return;
        }
        commit(p, view, work);
        announce(p, view, work, result);
        Bukkit.getPluginManager().callEvent(new EnchantRolledEvent(p, work, result));
        session.refresh();
    }

    private void announce(Player p, View view, ItemStack item, EnchantRollResult result) {
        EnchantEngine.State after = enchant.state(item);
        List<String> names = result.added().stream().map(a -> enchant.enchantLine(a.enchantment(), a.level()) + "<reset>").toList();
        int top = result.added().stream().mapToInt(AppliedEnchantment::level).max().orElse(0);
        enchant.send(p, "roll-success", enchant.placeholders(p, item, after, Var.mini("list", String.join(", ", names))), top);
        effect(p, view, "roll");
        for (AppliedEnchantment curse : result.curses()) {
            enchant.send(p, "roll-curse", enchant.placeholders(p, item, after,
                    Var.mini("curse", enchant.enchantLine(curse.enchantment(), curse.level()))), curse.level());
            effect(p, view, "curse");
        }
        if (result.grew()) {
            enchant.sendGrew(p, enchant.placeholders(p, item, after), after.capacity());
            effect(p, view, "grow");
        }
    }

    private void effect(Player p, View view, String key) {
        enchant.play(p, key);
        enchant.effect(p, key, view.block);
    }

    /** 비용을 모두 받으면 true. 받지 못하면 메시지를 보내고 false */
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private boolean charge(Player p, ItemStack item, View view, List<CostSpec> costs, EnchantEngine.State state) {
        CostContext context = context(p, item, view);
        List<CostSpec> missing = CostService.missing(costs, context);
        if (missing.isEmpty() && CostService.tryCharge(costs, context)) return true;
        if (missing.isEmpty()) enchant.send(p, "cost-failed", enchant.placeholders(p, item, state), 0);
        else enchant.send(p, "not-enough-cost", enchant.placeholders(p, item, state, Var.mini("missing", CostService.describe(missing))), 0);
        enchant.play(p, "no-cost");
        return false;
    }

    // ------------------------------------------------------------ 인챈트 고정 창
    /** 일반 → 저주, 이름순 */
    private List<Map.Entry<Enchantment, Integer>> sorted(ItemStack item) {
        List<Map.Entry<Enchantment, Integer>> list = new ArrayList<>(item.getEnchantments().entrySet());
        list.sort(Comparator.comparing((Map.Entry<Enchantment, Integer> e) -> enchant.isCurse(enchant.keyOf(e.getKey())))
                .thenComparing(e -> enchant.keyOf(e.getKey())));
        return list;
    }

    private void openLock(Player p, View view) {
        ItemStack real = source(p, view);
        if (real == null) {
            enchant.send(p, "source-missing", empty(p), 0);
            view.slot = -1;
            openMain(p, view);
            return;
        }
        EnchantEngine.State state = enchant.state(real);
        if (!enchant.config().lock().enabled() || real.getEnchantments().isEmpty()) {
            enchant.send(p, enchant.config().lock().enabled() ? "lock-no-enchants" : "lock-disabled", enchant.placeholders(p, real, state), 0);
            enchant.play(p, "invalid");
            return;
        }

        EnchantConfig.LockGui lg = enchant.config().lockGui();
        List<Map.Entry<Enchantment, Integer>> list = sorted(real);
        int perRow = lg.booksPerRow();
        int rows = Math.min(lg.maxRows(), 1 + (list.size() + perRow - 1) / perRow);
        SnowGui gui = base(p, lg.title(), rows, lg.design(), lg.design().name() + "_" + rows, lg.filler(), view).clickCooldown(lg.clickCooldown());

        gui.set(lg.itemColumn(), withInfo(real, lg.itemInfo(), ConfigItem.expand(enchant.slotLines(lg.itemInfo().lines()),
                details(p, real, state), Map.of(), TOKENS)));
        if (lg.back().enabled() && lg.back().item() != null) {
            int column = lg.back().column() != lg.itemColumn() ? lg.back().column() : lg.itemColumn() == 0 ? 1 : 0;
            gui.set(column, lg.back().item().build(empty(p), Map.of(), TOKENS, view.textured), click -> {
                Feedback.play(click.player(), darkforest.commonConfig().sound("select"));
                Scheduler.runEntity(plugin, click.player(), () -> openMain(click.player(), view));
            });
        }
        // 인챈트북: 줄마다 가운데 정렬
        for (int i = 0; i < list.size() && i < (rows - 1) * perRow; i++) {
            int row = i / perRow;
            int inRow = Math.min(perRow, list.size() - row * perRow);
            Enchantment enchantment = list.get(i).getKey();
            gui.set((1 + row) * 9 + (9 - inRow) / 2 + i % perRow, book(p, real, state, enchantment, list.get(i).getValue(), view),
                    click -> toggle(click.player(), view, enchantment));
        }
        gui.open(p);
        enchant.play(p, "select");
    }

    private SnowItem book(Player p, ItemStack real, EnchantEngine.State state, Enchantment enchantment, int level, View view) {
        EnchantConfig config = enchant.config();
        EnchantConfig.LockGui lg = config.lockGui();
        LockedEnchantment lock = state.locks().get(enchant.keyOf(enchantment));
        Map<String, Double> vars = enchant.vars(real, state, level);
        ConfigItem item;
        List<CostSpec> costs = List.of();
        if (lock != null && lock.permanent()) {
            item = lg.bookPermanent();
        } else if (lock != null) {
            item = config.lock().unlockEnabled() ? lg.bookUnlockable() : lg.bookLocked();
            if (config.lock().unlockEnabled()) costs = enchant.costs().unlockCosts(vars);
        } else if (config.lock().maxLocks() > 0 && state.userLocks() >= config.lock().maxLocks()) {
            item = lg.bookLimit();
        } else {
            item = lg.bookFree();
            costs = enchant.costs().lockCosts(vars);
        }
        if (item == null) item = new ConfigItem(Material.ENCHANTED_BOOK, "<enchant> <level>", List.of(), false, null);
        return item.build(enchant.placeholders(p, real, state, enchant.enchantTags(enchantment, level)),
                Map.of("costs", CostService.lines(costs, context(p, real, view), enchant.costs().lines())), TOKENS, view.textured);
    }

    private void toggle(Player p, View view, Enchantment enchantment) {
        if (!darkforest.enchant().isActive()) return;
        ItemStack real = source(p, view);
        int level = real == null ? 0 : real.getEnchantmentLevel(enchantment);
        if (level <= 0) {
            enchant.send(p, "source-missing", empty(p), 0);
            view.slot = real == null ? -1 : view.slot;
            Scheduler.runEntity(plugin, p, () -> openMain(p, view));
            return;
        }
        EnchantConfig.LockCfg config = enchant.config().lock();
        EnchantEngine.State state = enchant.state(real);
        LockedEnchantment existing = state.locks().get(enchant.keyOf(enchantment));
        Var tags = enchant.enchantTags(enchantment, level);
        String denied = existing != null && existing.permanent() ? "lock-permanent"
                : existing != null && !config.unlockEnabled() ? "unlock-disabled"
                : existing == null && config.maxLocks() > 0 && state.userLocks() >= config.maxLocks() ? "lock-limit" : null;
        if (denied != null) {
            enchant.send(p, denied, enchant.placeholders(p, real, state, tags), 0);
            enchant.play(p, "invalid");
            return;
        }

        boolean unlock = existing != null;
        EnchantLockEvent pre = new EnchantLockEvent(p, real, enchantment, level, unlock);
        Bukkit.getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            if (pre.getCancelMessage() != null) TextUtil.send(p, pre.getCancelMessage());
            return;
        }
        Map<String, Double> vars = enchant.vars(real, state, level);
        if (!charge(p, real, view, unlock ? enchant.costs().unlockCosts(vars) : enchant.costs().lockCosts(vars), state)) return;

        ItemStack work = real.clone();
        if (unlock) enchant.unlock(work, enchantment);
        else enchant.lock(work, enchantment, false);
        commit(p, view, work);
        enchant.send(p, unlock ? "unlock-success" : "lock-success", enchant.placeholders(p, work, enchant.state(work), tags), level);
        effect(p, view, unlock ? "unlock" : "lock");
        Bukkit.getPluginManager().callEvent(new EnchantLockedEvent(p, work, enchantment, level, !unlock));
        Scheduler.runEntity(plugin, p, () -> openLock(p, view)); // 줄 수와 책 상태가 바뀔 수 있어 새로 그림
    }
}
