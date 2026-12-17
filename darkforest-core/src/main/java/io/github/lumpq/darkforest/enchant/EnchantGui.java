package io.github.lumpq.darkforest.enchant;

import io.github.lumpq.darkforest.api.DarkforestApi;
import io.github.lumpq.darkforest.common.Common;
import io.github.lumpq.darkforest.common.cost.CostContext;
import io.github.lumpq.darkforest.common.cost.CostService;
import io.github.lumpq.darkforest.common.cost.CostSpec;
import io.github.lumpq.darkforest.common.gui.ConfigItem;
import io.github.lumpq.darkforest.enchant.api.EnchantApiEngine;
import io.github.lumpq.darkforest.enchant.api.event.EnchantLockEvent;
import io.github.lumpq.darkforest.enchant.api.event.EnchantLockedEvent;
import io.github.lumpq.darkforest.enchant.api.event.EnchantRollEvent;
import io.github.lumpq.darkforest.enchant.api.event.EnchantRolledEvent;
import io.github.lumpq.darkforest.pack.Pack;
import io.github.lumpq.darkforest.platform.PlatformItems;
import io.github.lumpq.darkforest.platform.PlatformScheduler;
import io.github.lumpq.darkforest.platform.PlatformText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.jetbrains.annotations.NotNull;

import java.util.*;

/** 인챈트 테이블을 대체하는 랜덤 인챈트 창 + 인챈트 고정 창 (force 의 ForceGui 와 같은 구조) */
public class EnchantGui implements Listener {
    private static final Set<String> MAIN_TOKENS = Set.of("enchants", "costs");
    private static final Set<String> BOOK_TOKENS = Set.of("costs");

    private final Map<UUID, Integer> lastClick = new HashMap<>();

    /** 플레이어 인벤토리에서 선택한 원본 아이템 */
    static final class Sel {
        int slot = -1;
        Material type;
        ItemStack snapshot;
        Location block;          // 사용한 인챈트 테이블 (명령어로 열면 null)
    }

    public static final class MainHolder implements InventoryHolder {
        private Inventory inv;
        final Sel sel = new Sel();
        ItemStack[] base = new ItemStack[0];
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    public static final class LockHolder implements InventoryHolder {
        private Inventory inv;
        Sel sel;
        int itemSlot;
        int backSlot = -1;
        final Map<Integer, String> books = new HashMap<>();
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    // ------------------------------------------------------------ 열기 / 접근 제한
    /** 시스템이 꺼져 있거나 gui.permission / restrictions.worlds 를 만족하지 못하는지 */
    public boolean isDenied(Player p) {
        if (!EnchantApiEngine.isActive()) return true;
        EnchantConfig.Gui g = Enchant.config().gui();
        if (!g.permission().isEmpty() && !p.hasPermission(g.permission())) return true;
        return !Enchant.config().restrictions().allows(p.getWorld().getName());
    }

    /** /renchant open 용: 제한되면 메시지를 보내고 열지 않음 */
    public void tryOpen(Player p) {
        if (!EnchantApiEngine.isActive()) {
            Enchant.send(p, "disabled", Enchant.placeholders(p, null, null), 0);
            return;
        }
        if (isDenied(p)) {
            Enchant.send(p, "gui-denied", Enchant.placeholders(p, null, null), 0);
            return;
        }
        open(p);
    }

    // 인챈트 테이블 열기 → 커스텀 GUI (gui.open-on-table: false 거나 제한된 경우에는 바닐라 인챈트 테이블)
    @EventHandler
    public void onTable(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player player)) return;
        if (e.getInventory().getType() != InventoryType.ENCHANTING) return;
        if (!Enchant.config().gui().openOnTable() || isDenied(player)) return;
        e.setCancelled(true);
        Sel sel = new Sel();
        sel.block = e.getInventory().getLocation();
        PlatformScheduler.runEntity(player, () -> openMain(player, sel));
    }

    public void open(Player p) { openMain(p, new Sel()); }

    private void openMain(Player p, Sel sel) {
        EnchantConfig.Gui g = Enchant.config().gui();
        MainHolder h = new MainHolder();
        h.sel.slot = sel.slot;
        h.sel.type = sel.type;
        h.sel.snapshot = sel.snapshot;
        h.sel.block = sel.block;
        h.inv = PlatformText.createInventory(h, g.size(), title(p, g.title(), g.design()));

        TagResolver base = Enchant.placeholders(p, null, null);
        if (g.filler() != null) {
            ItemStack filler = g.filler().build(base, Map.of(), MAIN_TOKENS);
            for (int i = 0; i < g.size(); i++) h.inv.setItem(i, filler);
        }
        for (EnchantConfig.Deco d : g.decorations()) {
            ItemStack it = d.item().build(base, Map.of(), MAIN_TOKENS);
            for (int slot : d.slots()) h.inv.setItem(slot, it);
        }
        h.base = h.inv.getContents().clone();
        refreshMain(h, p);
        p.openInventory(h.inv);
    }

    /** 일반 제목, 또는 리소스팩 배경 글리프 + 제목 (pack/ui/enchant/<n>.png) */
    private Component title(Player p, String title, EnchantConfig.Design d) {
        Component text = Common.mm(title);
        if (!d.enable() || !Pack.enabled()) return text;
        if (d.onlyWithPack() && Pack.doesNotHavePack(p)) return text;
        Component bg = Pack.background("ui", "enchant/" + d.name(), d.xOffset());
        if (bg == null) return text;
        return Component.empty().append(bg).append(d.showTitle() ? text : Component.empty());
    }

    // ------------------------------------------------------------ 공통
    private static boolean cooling(UUID id, int cd, Map<UUID, Integer> map) {
        int now = PlatformScheduler.currentTick();
        if (cd > 0 && now < map.getOrDefault(id, 0)) return true;
        map.put(id, now + cd);
        return false;
    }

    /** 선택한 원본이 아직 같은 아이템이면 그 아이템, 아니면 null */
    private ItemStack validSource(Sel sel, Player p) {
        if (sel.slot < 0) return null;
        ItemStack real = p.getInventory().getItem(sel.slot);
        if (real == null || real.getType().isAir() || real.getType() != sel.type
                || sel.snapshot == null || !real.isSimilar(sel.snapshot) || !Enchant.isEnchantable(real)) return null;
        return real;
    }

    private static void commit(Player p, Sel sel, ItemStack item) {
        p.getInventory().setItem(sel.slot, item);
        sel.snapshot = item.clone();
    }

    private CostContext ctx(Player p, ItemStack item, Sel sel) {
        return new CostContext(p, item, sel.slot, item.getType().name(), 0, 0);
    }

    /** 비용 확인 + 차감. 실패하면 메시지를 보내고 false */
    private boolean chargeCost(Player p, ItemStack item, Sel sel, List<CostSpec> costs, Enchant.State st) {
        if (costs.isEmpty()) return false;
        CostContext cctx = ctx(p, item, sel);
        List<CostSpec> missing = CostService.missing(costs, cctx);
        if (!missing.isEmpty()) {
            Enchant.send(p, "not-enough-cost", Enchant.placeholders(p, item, st,
                    Placeholder.component("missing", CostService.describe(missing))), 0);
            Enchant.play(p, "no-cost");
            return true;
        }
        if (CostService.chargeAll(costs, cctx)) {
            Enchant.send(p, "cost-failed", Enchant.placeholders(p, item, st), 0);
            Enchant.play(p, "no-cost");
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------ 이벤트
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Object holder = e.getView().getTopInventory().getHolder();
        if (!(holder instanceof MainHolder) && !(holder instanceof LockHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null) return;
        boolean top = e.getClickedInventory() == e.getView().getTopInventory();

        if (holder instanceof MainHolder h) {
            if (top) mainTopClick(p, h, e.getSlot());
            else selectItem(p, h, e.getSlot(), e.getCurrentItem());
        } else {
            LockHolder h = (LockHolder) holder;
            if (top) {
                lockTopClick(p, h, e.getSlot());
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        Object holder = e.getView().getTopInventory().getHolder();
        if (holder instanceof MainHolder || holder instanceof LockHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { lastClick.remove(e.getPlayer().getUniqueId()); }

    // ------------------------------------------------------------ 메인 창
    private void selectItem(Player p, MainHolder h, int slot, ItemStack clicked) {
        if (!Enchant.isEnchantable(clicked)) {
            Enchant.send(p, "not-enchantable", Enchant.placeholders(p, clicked, null), 0);
            Enchant.play(p, "invalid");
            return;
        }
        h.sel.slot = slot;
        h.sel.type = Objects.requireNonNull(clicked).getType();
        h.sel.snapshot = clicked.clone();
        refreshMain(h, p);
        Enchant.play(p, "select");
    }

    private void mainTopClick(Player p, MainHolder h, int slot) {
        if (h.sel.slot < 0) return;
        EnchantConfig.Gui g = Enchant.config().gui();
        if (g.settings().enabled() && slot == g.settings().slot()) {
            Sel sel = h.sel;
            PlatformScheduler.runEntity(p, () -> openLock(p, sel));
            return;
        }
        boolean rollBtn = (slot == g.targetSlot() && g.targetClickRoll())
                || (g.roll().enabled() && g.roll().click() && slot == g.roll().slot());
        if (rollBtn) roll(p, h);
    }

    private void roll(Player p, MainHolder h) {
        if (cooling(p.getUniqueId(), Enchant.config().gui().clickCooldown(), lastClick)) return;
        if (!EnchantApiEngine.isActive()) return;

        ItemStack real = validSource(h.sel, p);
        if (real == null) {
            Enchant.send(p, "source-missing", Enchant.placeholders(p, null, null), 0);
            h.sel.slot = -1;
            refreshMain(h, p);
            return;
        }
        Enchant.State st = Enchant.state(real);
        if (Enchant.freeSlots(st) <= 0) {
            Enchant.send(p, "roll-all-locked", Enchant.placeholders(p, real, st), 0);
            Enchant.play(p, "invalid");
            return;
        }

        EnchantRollEvent pre = new EnchantRollEvent(p, real, st.capacity(), st.rolls());
        Bukkit.getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            if (pre.getCancelMessage() != null) PlatformText.send(p, pre.getCancelMessage());
            return;
        }

        // 복사본에 먼저 굴려 보고(후보가 없으면 비용을 받지 않음), 비용을 낸 뒤에만 실제 아이템에 반영
        ItemStack work = real.clone();
        Enchant.RollResult result = Enchant.roll(work);
        if (result.added().isEmpty() && result.curses().isEmpty()) {
            Enchant.send(p, "roll-no-candidates", Enchant.placeholders(p, real, st), 0);
            Enchant.play(p, "invalid");
            return;
        }
        List<CostSpec> costs = Enchant.costs().rollCosts(Enchant.vars(real, st, 0));
        if (chargeCost(p, real, h.sel, costs, st)) {
            refreshMain(h, p);
            return;
        }
        commit(p, h.sel, work);

        Enchant.State after = Enchant.state(work);
        List<Component> names = new ArrayList<>();
        int top = 0;
        for (Enchant.Applied a : result.added()) {
            names.add(Enchant.enchantLine(a.enchantment(), a.level()));
            top = Math.max(top, a.level());
        }
        Component list = Component.join(JoinConfiguration.separator(Component.text(", ")), names);
        Enchant.send(p, "roll-success", Enchant.placeholders(p, work, after, Placeholder.component("list", list)), top);
        Enchant.play(p, "roll");
        Enchant.effect(p, "roll", h.sel.block);

        for (Enchant.Applied c : result.curses()) {
            Enchant.send(p, "roll-curse", Enchant.placeholders(p, work, after,
                    Placeholder.component("curse", Enchant.enchantLine(c.enchantment(), c.level()))), c.level());
            Enchant.play(p, "curse");
            Enchant.effect(p, "curse", h.sel.block);
        }
        if (result.grew()) {
            Enchant.sendGrew(p, Enchant.placeholders(p, work, after), after.capacity());
            Enchant.play(p, "grow");
            Enchant.effect(p, "grow", h.sel.block);
        }

        Common.debug(p.getName() + " " + work.getType() + " roll -> " + result.added().size() + " enchants, "
                + result.curses().size() + " curses, capacity " + result.capacityBefore() + " -> " + result.capacityAfter());
        Bukkit.getPluginManager().callEvent(new EnchantRolledEvent(p, work, apiResult(result)));
        refreshMain(h, p);
    }

    private static DarkforestApi.RollResult apiResult(Enchant.RollResult result) {
        return new DarkforestApi.RollResult(
                result.added().stream().map(EnchantGui::apiEnchantment).toList(),
                result.curses().stream().map(EnchantGui::apiEnchantment).toList(),
                result.grew(), result.capacityBefore(), result.capacityAfter());
    }

    private static DarkforestApi.AppliedEnchantment apiEnchantment(Enchant.Applied applied) {
        return new DarkforestApi.AppliedEnchantment(applied.key(), applied.enchantment(), applied.level());
    }

    /** 가운데 칸에는 항상 "원본의 복제본 + 안내 lore" 만 표시 (원본에는 아무것도 쓰지 않음) */
    private void refreshMain(MainHolder h, Player p) {
        EnchantConfig.Gui g = Enchant.config().gui();
        ItemStack real = validSource(h.sel, p);
        if (real == null) {
            h.sel.slot = -1;
            TagResolver base = Enchant.placeholders(p, null, null);
            h.inv.setItem(g.targetSlot(), g.targetEmpty() != null ? g.targetEmpty().build(base, Map.of(), MAIN_TOKENS) : null);
            panel(h, g.roll(), g.roll().empty(), base, Map.of());
            panel(h, g.settings(), g.settings().empty(), base, Map.of());
            return;
        }

        Enchant.State st = Enchant.state(real);
        int free = Enchant.freeSlots(st);
        boolean blocked = free <= 0;
        double growth = Enchant.growthChance(real, st);
        TagResolver res = Enchant.placeholders(p, real, st,
                Placeholder.unparsed("growth", Common.fmt(growth)),
                Placeholder.unparsed("free", String.valueOf(free)));

        Map<String, List<Component>> blocks = new HashMap<>();
        blocks.put("enchants", Enchant.enchantLines(real, st));
        List<CostSpec> costs = Enchant.costs().rollCosts(Enchant.vars(real, st, 0));
        blocks.put("costs", CostService.lines(costs, ctx(p, real, h.sel), Enchant.costs().lines()));

        ItemStack display = real.clone();
        EnchantConfig.TargetInfo ti = g.targetInfo();
        if (ti.enabled()) {
            appendInfo(display, ConfigItem.expand(Enchant.slotLines(blocked && !ti.blockedLines().isEmpty() ? ti.blockedLines() : ti.lines()),
                    res, blocks, MAIN_TOKENS), ti);
        }
        h.inv.setItem(g.targetSlot(), display);

        panel(h, g.roll(), blocked ? g.roll().blocked() : g.roll().ready(), res, blocks);
        boolean lockOk = Enchant.config().lock().enabled() && !real.getEnchantments().isEmpty();
        panel(h, g.settings(), lockOk ? g.settings().ready() : g.settings().blocked(), res, blocks);
    }

    private void panel(MainHolder h, EnchantConfig.Panel pn, ConfigItem gi, TagResolver res,
                       Map<String, List<Component>> blocks) {
        if (!pn.enabled()) return;
        h.inv.setItem(pn.slot(), gi != null ? gi.build(res, blocks, MAIN_TOKENS) : h.base[pn.slot()]);
    }

    private static void appendInfo(ItemStack item, List<Component> info, EnchantConfig.TargetInfo ti) {
        if (info.isEmpty()) return;
        PlatformItems.editMeta(item, meta -> {
            List<Component> lore = meta.hasLore() ? new ArrayList<>(PlatformText.lore(meta)) : new ArrayList<>();
            boolean sep = !ti.separator().isEmpty() && !lore.isEmpty();
            if (ti.top()) {
                List<Component> block = new ArrayList<>(info);
                if (sep) block.add(Common.mm(ti.separator()));
                lore.addAll(0, block);
            } else {
                if (sep) lore.add(Common.mm(ti.separator()));
                lore.addAll(info);
            }
            PlatformText.lore(meta, lore);
        });
    }

    // ------------------------------------------------------------ 인챈트 고정 창
    /** 인챈트를 종류 순서(일반 → 저주, 이름순)로 정렬한 목록 */
    private static List<Map.Entry<Enchantment, Integer>> sortedEnchants(ItemStack item) {
        List<Map.Entry<Enchantment, Integer>> list = new ArrayList<>(item.getEnchantments().entrySet());
        list.sort(Comparator.comparing((Map.Entry<Enchantment, Integer> en) -> Enchant.isCurse(Enchant.keyOf(en.getKey())))
                .thenComparing(en -> Enchant.keyOf(en.getKey())));
        return list;
    }

    /** 고정 창 줄 수: 첫 줄(아이템) + 인챈트북 줄들 */
    private static int lockRows(int enchants) {
        EnchantConfig.LockGui lg = Enchant.config().lockGui();
        int bookRows = Math.max(1, (enchants + lg.booksPerRow() - 1) / lg.booksPerRow());
        return Math.min(lg.maxRows(), 1 + bookRows);
    }

    private void openLock(Player p, Sel sel) {
        ItemStack real = validSource(sel, p);
        if (real == null) {
            Enchant.send(p, "source-missing", Enchant.placeholders(p, null, null), 0);
            openMain(p, sel);
            return;
        }
        Enchant.State st = Enchant.state(real);
        if (!Enchant.config().lock().enabled()) {
            Enchant.send(p, "lock-disabled", Enchant.placeholders(p, real, st), 0);
            Enchant.play(p, "invalid");
            return;
        }
        if (real.getEnchantments().isEmpty()) {
            Enchant.send(p, "lock-no-enchants", Enchant.placeholders(p, real, st), 0);
            Enchant.play(p, "invalid");
            return;
        }
        EnchantConfig.LockGui lg = Enchant.config().lockGui();
        LockHolder h = new LockHolder();
        h.sel = sel;
        h.inv = PlatformText.createInventory(h, lockRows(real.getEnchantments().size()) * 9,
                title(p, lg.title(), lg.design()));
        fillLock(h, p);
        p.openInventory(h.inv);
        Enchant.play(p, "select");
    }

    /** 고정 창의 모든 칸을 다시 그림. 줄 수가 달라져야 하면 창을 새로 염 */
    private void fillLock(LockHolder h, Player p) {
        ItemStack real = validSource(h.sel, p);
        if (real == null) {
            PlatformScheduler.runEntity(p, () -> openMain(p, h.sel));
            return;
        }
        List<Map.Entry<Enchantment, Integer>> list = sortedEnchants(real);
        if (list.isEmpty() || lockRows(list.size()) * 9 != h.inv.getSize()) {
            Sel sel = h.sel;
            PlatformScheduler.runEntity(p, () -> {
                if (list.isEmpty()) openMain(p, sel); else openLock(p, sel);
            });
            return;
        }

        EnchantConfig lcfg = Enchant.config();
        EnchantConfig.LockGui lg = lcfg.lockGui();
        Enchant.State st = Enchant.state(real);
        int size = h.inv.getSize();
        Inventory inv = h.inv;
        inv.clear();
        h.books.clear();

        TagResolver base = Enchant.placeholders(p, real, st);
        if (lg.filler() != null) {
            ItemStack filler = lg.filler().build(base, Map.of(), BOOK_TOKENS);
            for (int i = 0; i < size; i++) inv.setItem(i, filler);
        }

        // 현재 아이템 (첫 줄)
        h.itemSlot = lg.itemColumn();
        int userLocks = st.userLocks();
        TagResolver itemRes = Enchant.placeholders(p, real, st,
                Placeholder.unparsed("locked", String.valueOf(st.locks().size())),
                Placeholder.unparsed("free", String.valueOf(Enchant.freeSlots(st))));
        ItemStack display = real.clone();
        if (lg.itemInfo().enabled()) {
            appendInfo(display, ConfigItem.expand(Enchant.slotLines(lg.itemInfo().lines()), itemRes, Map.of(), BOOK_TOKENS), lg.itemInfo());
        }
        inv.setItem(h.itemSlot, display);

        // 돌아가기 버튼
        h.backSlot = -1;
        if (lg.back().enabled() && lg.back().item() != null) {
            int col = lg.back().column() == lg.itemColumn() ? (lg.itemColumn() == 0 ? 1 : 0) : lg.back().column();
            h.backSlot = col;
            inv.setItem(col, lg.back().item().build(base, Map.of(), BOOK_TOKENS));
        }

        // 인챈트북: 줄마다 가운데 정렬
        int perRow = lg.booksPerRow();
        int capacity = (size / 9 - 1) * perRow;
        for (int i = 0; i < list.size() && i < capacity; i++) {
            int row = i / perRow;
            int inRow = Math.min(perRow, list.size() - row * perRow);
            int start = (9 - inRow) / 2;
            int slot = (1 + row) * 9 + start + (i % perRow);
            Map.Entry<Enchantment, Integer> en = list.get(i);
            String key = Enchant.keyOf(en.getKey());
            h.books.put(slot, key);
            inv.setItem(slot, book(p, real, st, en.getKey(), en.getValue(), key, userLocks, h.sel));
        }
    }

    private ItemStack book(Player p, ItemStack real, Enchant.State st, Enchantment e, int level, String key,
                           int userLocks, Sel sel) {
        EnchantConfig c = Enchant.config();
        EnchantConfig.LockGui lg = c.lockGui();
        Enchant.Lock lock = st.locks().get(key);
        ConfigItem ci;
        List<CostSpec> costs = List.of();
        if (lock != null) {
            if (lock.permanent()) {
                ci = lg.bookPermanent();
            } else if (c.lock().unlockEnabled()) {
                ci = lg.bookUnlockable();
                costs = Enchant.costs().unlockCosts(Enchant.vars(real, st, level));
            } else {
                ci = lg.bookLocked();
            }
        } else if (c.lock().maxLocks() > 0 && userLocks >= c.lock().maxLocks()) {
            ci = lg.bookLimit();
        } else {
            ci = lg.bookFree();
            costs = Enchant.costs().lockCosts(Enchant.vars(real, st, level));
        }
        if (ci == null) ci = new ConfigItem(Material.ENCHANTED_BOOK, "<enchant> <level>", List.of(), false);

        TagResolver res = TagResolver.resolver(Enchant.placeholders(p, real, st), Enchant.enchantTags(e, level));
        Map<String, List<Component>> blocks = Map.of("costs",
                CostService.lines(costs, ctx(p, real, sel), Enchant.costs().lines()));
        ItemStack item = ci.build(res, blocks, BOOK_TOKENS);
        if (item.getType() == Material.ENCHANTED_BOOK) {
            PlatformItems.editMeta(item, EnchantmentStorageMeta.class, m -> m.addStoredEnchant(e, level, true));
        }
        return item;
    }

    private void lockTopClick(Player p, LockHolder h, int slot) {
        if (slot == h.backSlot) {
            Sel sel = h.sel;
            PlatformScheduler.runEntity(p, () -> openMain(p, sel));
            Enchant.play(p, "select");
            return;
        }
        String key = h.books.get(slot);
        if (key != null) toggleLock(p, h, key);
    }

    private void toggleLock(Player p, LockHolder h, String key) {
        if (cooling(p.getUniqueId(), Enchant.config().lockGui().clickCooldown(), lastClick)) return;
        if (!EnchantApiEngine.isActive()) return;

        ItemStack real = validSource(h.sel, p);
        Enchantment e = Enchant.enchantmentOf(key);
        if (real == null || e == null || real.getEnchantmentLevel(e) <= 0) {
            Enchant.send(p, "source-missing", Enchant.placeholders(p, null, null), 0);
            fillLock(h, p);
            return;
        }
        EnchantConfig c = Enchant.config();
        Enchant.State st = Enchant.state(real);
        int level = real.getEnchantmentLevel(e);
        Enchant.Lock existing = st.locks().get(key);
        TagResolver tags = Enchant.enchantTags(e, level);
        boolean unlock = existing != null;

        if (unlock) {
            if (existing.permanent()) {
                Enchant.send(p, "lock-permanent", Enchant.placeholders(p, real, st, tags), 0);
                Enchant.play(p, "invalid");
                return;
            }
            if (!c.lock().unlockEnabled()) {
                Enchant.send(p, "unlock-disabled", Enchant.placeholders(p, real, st, tags), 0);
                Enchant.play(p, "invalid");
                return;
            }
        } else if (c.lock().maxLocks() > 0 && st.userLocks() >= c.lock().maxLocks()) {
            Enchant.send(p, "lock-limit", Enchant.placeholders(p, real, st, tags), 0);
            Enchant.play(p, "invalid");
            return;
        }

        EnchantLockEvent pre = new EnchantLockEvent(p, real, e, level, unlock);
        Bukkit.getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            if (pre.getCancelMessage() != null) PlatformText.send(p, pre.getCancelMessage());
            return;
        }

        Map<String, Double> vars = Enchant.vars(real, st, level);
        List<CostSpec> costs = unlock ? Enchant.costs().unlockCosts(vars) : Enchant.costs().lockCosts(vars);
        if (chargeCost(p, real, h.sel, costs, st)) {
            fillLock(h, p);
            return;
        }

        if (unlock) Enchant.unlock(real, e); else Enchant.lock(real, e, false);
        commit(p, h.sel, real);

        Enchant.State after = Enchant.state(real);
        Enchant.send(p, unlock ? "unlock-success" : "lock-success", Enchant.placeholders(p, real, after, tags), level);
        Enchant.play(p, unlock ? "unlock" : "lock");
        Enchant.effect(p, "lock", h.sel.block);
        Common.debug(p.getName() + " " + real.getType() + (unlock ? " unlock " : " lock ") + key);
        Bukkit.getPluginManager().callEvent(new EnchantLockedEvent(p, real, e, level, !unlock));
        fillLock(h, p);
    }
}
