package io.github.lumpq.darkforest.core.enhance;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.gui.ConfigItem;
import io.github.lumpq.darkforest.core.cost.CostService;
import io.github.lumpq.darkforest.core.cost.CostSpec;
import io.github.lumpq.darkforest.core.enhance.cost.CostConfig;
import io.github.lumpq.darkforest.core.enhance.cost.ProtectionService;
import io.github.lumpq.darkforest.core.enhance.lore.PreviewRenderer;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.cost.CostContext;
import io.github.lumpq.darkforest.enhance.EnhanceChance;
import io.github.lumpq.darkforest.enhance.EnhanceResult;
import io.github.lumpq.darkforest.enhance.event.EnhanceEvent;
import io.github.lumpq.darkforest.enhance.event.EnhancedEvent;
import io.github.lumpq.snowlib.event.SnowEvents;
import io.github.lumpq.snowlib.gui.GuiSession;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.GuiTexture;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 모루를 대체하는 강화 창입니다. 창 자체는 SnowGui가 관리하며, 원본 아이템은 플레이어 인벤토리에 그대로 둡니다. */
public final class EnhanceGui {
    /** lore 에서 한 줄 전체가 이 토큰이면 해당 블록으로 확장됨 */
    private static final Set<String> TOKENS = Set.of("chances", "costs", "stats", "skills", "protections", "item");
    private static final String ID = "darkforest-enhance";
    private static final String VIEW = "view";

    /** 창 하나의 선택 상태 */
    private static final class View {
        final Location block;               // 사용한 모루 (명령어로 열면 null)
        final boolean textured;
        int sourceSlot = -1;                // 플레이어 인벤토리 상 원본 위치
        ItemStack snapshot;                 // 선택한 원본의 복사본 (중간에 바뀌었는지 확인용)

        View(Location block, boolean textured) {
            this.block = block;
            this.textured = textured;
        }
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final EnhanceEngine enhance;

    public EnhanceGui(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.enhance = darkforest.enhanceEngine();
    }

    public void register() {
        SnowEvents.on(plugin, InventoryOpenEvent.class).ignoreCancelled().handle(this::onAnvil);
        SnowEvents.on(plugin, InventoryClickEvent.class, this::onInventoryClick);
    }

    // ------------------------------------------------------------ 열기 / 접근 제한
    /** gui.permission 과 restrictions.worlds 를 만족하는지 */
    private boolean isDenied(Player p) {
        if (!darkforest.enhance().isActive()) return true;
        EnhanceConfig.Gui g = enhance.config().gui();
        if (!g.permission().isEmpty() && !p.hasPermission(g.permission())) return true;
        return !enhance.config().restrictions().allows(p.getWorld().getName());
    }

    /** 제한에 걸리면 안내 메시지를 보냄 */
    public void open(Player p) {
        if (!darkforest.enhance().isActive()) enhance.send(p, "disabled", empty(p), 0);
        else if (isDenied(p)) enhance.send(p, "gui-denied", empty(p), 0);
        else open(p, null);
    }

    // 모루 열기 → 강화 창 (gui.open-on-anvil: false 거나 제한된 경우에는 바닐라 모루)
    private void onAnvil(InventoryOpenEvent e) {
        if (e.getInventory().getType() != InventoryType.ANVIL || !(e.getPlayer() instanceof Player player)) return;
        if (!enhance.config().gui().openOnAnvil() || isDenied(player)) return;
        e.setCancelled(true);
        Location block = e.getInventory().getLocation();
        Scheduler.runEntity(plugin, player, () -> open(player, block));
    }

    private void open(Player p, Location block) {
        EnhanceConfig.Gui g = enhance.config().gui();
        if (enhance.config().lore().refreshOnGuiOpen()) enhance.refreshInventory(p);

        GuiTexture texture = g.design().enable() && g.rows() == g.design().rows()
                ? darkforest.textures().gui(p, g.design().name()) : null;
        View view = new View(block, texture != null);
        SnowGui gui = SnowGui.of(plugin, texture == null ? g.title() : g.design().showTitle() ? darkforest.textures().heading(g.design().name(), g.title()) : "")
                .id(ID).rows(g.rows()).lockPlayerInventory().clickCooldown(g.clickCooldown())
                .onOpen(session -> session.data().put(VIEW, view));
        if (texture != null) {
            gui.texture(texture);
        } else { // 배경 이미지가 있으면 유리판이 그림을 가리므로 채우지 않음
            if (g.filler() != null) gui.fill(build(g.filler(), empty(p), Map.of(), view));
            for (EnhanceConfig.Deco d : g.decorations()) gui.set(d.slots(), build(d.item(), empty(p), Map.of(), view), null);
        }
        gui.dynamic(g.targetSlot(), viewer -> target(viewer, view), click -> {
            if (g.targetClickEnhance()) enhance(click.player(), view, click.session());
        });
        panel(gui, g.info(), view);
        panel(gui, g.anvil(), view);
        runeButton(gui, p, block);
        gui.open(p);
    }

    /** 룬 각인 창으로 넘어가는 버튼. runes.yml 의 anvil-button */
    private void runeButton(SnowGui gui, Player player, Location block) {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("runes.anvil-button");
        if (s == null || !s.getBoolean("enabled", true) || darkforest.engraver() == null || !darkforest.engraver().enabled()) return;
        ConfigItem item = ConfigItem.parse(s, Material.AMETHYST_CLUSTER, plugin.getLogger(), false, "runes.yml");
        gui.set(s.getInt("slot", 0), item.build(Var.all(), Map.of(), Set.of(), darkforest.textures().visibleTo(player)),
                click -> Scheduler.runEntity(plugin, click.player(), () -> darkforest.engraver().open(click.player(), again -> open(again, block))));
    }

    private void panel(SnowGui gui, EnhanceConfig.Panel panel, View view) {
        if (!panel.enabled()) return;
        gui.dynamic(panel.slot(), viewer -> {
            Preview preview = preview(viewer, view);
            ConfigItem item = preview == null ? panel.empty() : preview.maxed() ? panel.max() : panel.ready();
            return item == null ? SnowItem.of(Material.AIR)
                    : build(item, preview == null ? empty(viewer) : preview.vars(), preview == null ? Map.of() : preview.blocks(), view);
        }, click -> {
            if (panel.clickEnhance()) enhance(click.player(), view, click.session());
        });
    }

    /** 내 인벤토리 클릭: 강화할 아이템 선택. 이동은 SnowGui가 막음 */
    private void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof GuiSession session) || !ID.equals(session.gui().id())) return;
        if (e.getRawSlot() < e.getView().getTopInventory().getSize() || !(e.getWhoClicked() instanceof Player p)) return;
        if (!(session.data().get(VIEW) instanceof View view)) return;
        ItemStack clicked = e.getCurrentItem();
        if (ItemUtil.isEmpty(clicked)) return;
        if (!enhance.isEnhanceable(clicked)) {
            enhance.send(p, "not-enhanceable", enhance.placeholders(p, clicked, 0, 0, enhance.config().maxLevel(), null), 0);
            enhance.play(p, "invalid");
            return;
        }
        view.sourceSlot = e.getSlot();
        view.snapshot = clicked.clone();
        session.refresh();
        enhance.play(p, "select");
    }

    // ------------------------------------------------------------ 표시
    private record Preview(ItemStack item, int level, int max, Var vars, Map<String, List<String>> blocks) {
        boolean maxed() { return level >= max; }
    }

    private Var empty(Player p) {
        return enhance.placeholders(p, null, 0, 0, enhance.config().maxLevel(), null);
    }

    /** 선택한 원본이 아직 같은 아이템이면 그 아이템, 아니면 null */
    private ItemStack source(Player p, View view) {
        if (view.sourceSlot < 0) return null;
        ItemStack real = p.getInventory().getItem(view.sourceSlot);
        return real != null && real.isSimilar(view.snapshot) && enhance.isEnhanceable(real) ? real : null;
    }

    private Preview preview(Player p, View view) {
        ItemStack real = source(p, view);
        if (real == null) return null;
        EnhanceConfig.Rule rule = enhance.ruleOf(real);
        int level = enhance.getLevel(real);
        int max = rule.maxLevel();
        if (level >= max) return new Preview(real, level, max, enhance.placeholders(p, real, level, level, max, null), Map.of("item", ItemUtil.lore(real.getItemMeta())));

        EnhanceChance chance = enhance.chance(rule, level + 1);
        CostContext context = new CostContext(p, real, view.sourceSlot, rule.name(), level, level + 1);
        Map<String, List<String>> blocks = new HashMap<>();
        blocks.put("item", ItemUtil.lore(real.getItemMeta()));
        blocks.put("chances", PreviewRenderer.chanceLines(enhance, chance, level, max));
        blocks.put("costs", CostService.lines(enhance.costs().costsFor(rule, level + 1), context, enhance.costs().lines().base()));
        blocks.put("stats", PreviewRenderer.statLines(enhance, rule, level, real));
        blocks.put("skills", PreviewRenderer.skillLines(enhance, rule, level, real));
        blocks.put("protections", ProtectionService.protectionLines(enhance, rule, level + 1, chance, context));
        return new Preview(real, level, max, enhance.placeholders(p, real, level, level, max, chance), blocks);
    }

    /** 가운데 칸에는 항상 "원본의 복제본 + 안내 lore" 만 표시 */
    private SnowItem target(Player p, View view) {
        EnhanceConfig.Gui g = enhance.config().gui();
        Preview preview = preview(p, view);
        if (preview == null) {
            return g.targetEmpty() == null ? SnowItem.of(Material.AIR) : build(g.targetEmpty(), empty(p), Map.of(), view);
        }
        EnhanceConfig.TargetInfo info = g.targetInfo();
        SnowItem item = SnowItem.of(preview.item());
        if (!info.enabled()) return item;
        List<String> lines = ConfigItem.expand(preview.maxed() ? info.maxLines() : info.lines(), preview.vars(), preview.blocks(), TOKENS);
        return item.lore(ConfigItem.attach(ItemUtil.lore(preview.item().getItemMeta()), lines, info.top(), info.separator()).toArray(String[]::new));
    }

    private static SnowItem build(ConfigItem item, Var vars, Map<String, List<String>> blocks, View view) {
        return item.build(vars, blocks, TOKENS, view.textured);
    }

    // ------------------------------------------------------------ 강화
    private void enhance(Player p, View view, GuiSession session) {
        if (view.sourceSlot < 0 || !darkforest.enhance().isActive()) return;
        ItemStack real = source(p, view);
        if (real == null) {
            enhance.send(p, "source-missing", empty(p), 0);
            view.sourceSlot = -1;
            session.refresh();
            return;
        }
        EnhanceConfig.Rule rule = enhance.ruleOf(real);
        int level = enhance.getLevel(real);
        int max = rule.maxLevel();
        if (level >= max) {
            enhance.send(p, "max-level", enhance.placeholders(p, real, level, level, max, null), level);
            enhance.play(p, "max");
            return;
        }

        int target = level + 1;
        // 다른 플러그인이 강화를 막거나 확률을 바꿀 수 있음
        EnhanceEvent pre = new EnhanceEvent(p, real, rule, level, target, enhance.chance(rule, target));
        Bukkit.getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            if (pre.getCancelMessage() != null) TextUtil.send(p, pre.getCancelMessage());
            return;
        }
        EnhanceChance chance = normalize(pre.getChance());

        // 비용을 먼저 받고, 결과에 따라 환급
        List<CostSpec> costs = enhance.costs().costsFor(rule, target);
        CostContext context = new CostContext(p, real, view.sourceSlot, rule.name(), level, target);
        Var vars = enhance.placeholders(p, real, level, level, max, chance);
        List<CostSpec> missing = CostService.missing(costs, context);
        if (!missing.isEmpty() || !CostService.tryCharge(costs, context)) {
            if (missing.isEmpty()) enhance.send(p, "cost-failed", vars, level);
            else enhance.send(p, "not-enough-cost", Var.all(Var.mini("missing", CostService.describe(missing)), vars), level);
            enhance.play(p, "no-cost");
            session.refresh();
            return;
        }

        int slot = view.sourceSlot;
        ItemStack original = real.clone();
        EnhanceResult result;
        CostConfig.Protection protection = null;
        EnhanceResult blocked = null;
        ItemStack snapshot;
        int resultLevel = level;
        try {
            result = EnhanceEngine.roll(chance);
            if (result == EnhanceResult.DOWN && level == 0) result = EnhanceResult.FAIL; // 0강은 더 내려갈 곳이 없음

            // 보호 아이템: 파괴/하락이 나오면 보유 중인 보호 아이템을 소모하고 실패(유지)로 바꿈
            if (result == EnhanceResult.DESTROY || result == EnhanceResult.DOWN) {
                CostConfig.Protection available = ProtectionService.availableProtection(enhance, rule, target, EnhanceEngine.key(result), context);
                if (available != null && ProtectionService.consumeProtection(enhance, available, context)) {
                    protection = available;
                    blocked = result;
                    result = EnhanceResult.FAIL;
                }
            }

            snapshot = real.clone();   // 이벤트/메시지/기록용
            switch (result) {
                case SUCCESS -> {
                    resultLevel = target;
                    enhance.setLevel(real, target);
                    if (target >= max) enhance.onMaxLevel(p, real, target, max, view.block);
                    commit(p, view, real);
                }
                case DOWN -> {
                    resultLevel = level - 1;
                    enhance.setLevel(real, resultLevel);
                    commit(p, view, real);
                }
                case DESTROY -> {
                    p.getInventory().setItem(slot, null);
                    view.sourceSlot = -1;
                }
                case FAIL -> { }
            }
        } catch (RuntimeException | LinkageError error) {
            p.getInventory().setItem(slot, original);
            view.sourceSlot = slot;
            view.snapshot = original.clone();
            if (protection != null) enhance.costs().items().give(p, protection.item(), protection.amount());
            CostService.refund(costs, context, 100);
            plugin.getLogger().warning("강화 결과 적용에 실패해 비용을 환급했습니다: " + error);
            session.refresh();
            return;
        }

        CostService.refund(costs, context, enhance.costs().refundPercent(EnhanceEngine.key(result)));
        announce(p, view, snapshot, level, resultLevel, max, chance, result, protection, blocked);
        enhance.logEnhance(p, snapshot, level, resultLevel, result, protection != null);
        Bukkit.getPluginManager().callEvent(new EnhancedEvent(p, snapshot, rule, level, resultLevel, result, protection != null));
        session.refresh();
    }

    private void announce(Player p, View view, ItemStack item, int from, int to, int max, EnhanceChance chance,
                          EnhanceResult result, CostConfig.Protection protection, EnhanceResult blocked) {
        Var vars = enhance.placeholders(p, item, to, from, max, chance);
        String effect;
        if (protection != null) {
            String key = EnhanceEngine.key(blocked);
            enhance.send(p, "protected", Var.all(Var.mini("protection", protection.name()),
                    Var.text("blocked", enhance.costs().lines().protectNames().getOrDefault(key, key)), vars), to);
            effect = "protect";
        } else {
            enhance.send(p, enhance.messageKey(result, chance), vars, to);
            effect = EnhanceEngine.key(result);
        }
        enhance.play(p, effect);
        enhance.playEffect(p, effect, view.block);
    }

    private static void commit(Player p, View view, ItemStack item) {
        p.getInventory().setItem(view.sourceSlot, item);
        view.snapshot = item.clone();
    }

    /** 이벤트에서 바뀐 확률을 0~100 범위로 정리하고, 합이 100을 넘으면 비율에 맞게 줄임 */
    static EnhanceChance normalize(EnhanceChance chance) {
        double success = clamp(chance.success());
        double down = clamp(chance.down());
        double destroy = clamp(chance.destroy());
        double scale = Math.min(1, 100 / Math.max(1e-9, success + down + destroy));
        return new EnhanceChance(success * scale, down * scale, destroy * scale, clamp(chance.downOnFail()), clamp(chance.destroyOnFail()));
    }

    private static double clamp(double value) {
        return Double.isFinite(value) ? Math.clamp(value, 0, 100) : 0;
    }
}
