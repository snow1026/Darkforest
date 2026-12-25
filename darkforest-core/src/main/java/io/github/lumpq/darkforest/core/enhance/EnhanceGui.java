package io.github.lumpq.darkforest.core.enhance;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.gui.ConfigItem;
import io.github.lumpq.darkforest.core.cost.CostService;
import io.github.lumpq.darkforest.core.cost.CostSpec;
import io.github.lumpq.darkforest.core.enhance.cost.CostConfig;
import io.github.lumpq.darkforest.core.enhance.cost.ProtectionService;
import io.github.lumpq.darkforest.core.enhance.lore.PreviewRenderer;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.cost.CostContext;
import io.github.lumpq.darkforest.enhance.EnhanceChance;
import io.github.lumpq.darkforest.enhance.EnhanceResult;
import io.github.lumpq.darkforest.enhance.event.EnhanceEvent;
import io.github.lumpq.darkforest.enhance.event.EnhancedEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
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
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.*;

/** 모루를 대체하는 강화 창 */
public class EnhanceGui implements Listener {
    /** lore 에서 한 줄 전체가 이 토큰이면 해당 블록으로 확장됨 */
    private static final Set<String> TOKENS = Set.of("chances", "costs", "stats", "skills", "protections");

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final EnhanceEngine enhance;
    private final EnhanceApiImpl enhanceApi;
    private final Map<UUID, Integer> lastClick = new HashMap<>();

    public EnhanceGui(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.enhance = darkforest.enhanceEngine();
        this.enhanceApi = darkforest.enhance();
    }

    public static final class Holder implements InventoryHolder {
        private Inventory inv;
        int targetSlot;
        int infoSlot;
        int anvilSlot;
        Location block;               // 사용한 모루 (명령어로 열면 null)
        int sourceSlot = -1;          // 플레이어 인벤토리 상 원본 위치
        Material sourceType = null;
        ItemStack sourceSnapshot = null;       // 선택한 원본의 복사본 (중간에 바뀌었는지 확인용)
        ItemStack[] base = new ItemStack[0];   // 바닥(필러/장식)만 그려진 상태 - 아이콘을 지울 때 복원용
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    // ------------------------------------------------------------ 열기 / 접근 제한
    /** gui.permission 과 restrictions.worlds 를 만족하는지 */
    public boolean isDenied(Player p) {
        if (!enhanceApi.isActive()) return true;   // config.yml enhance.enabled: false
        EnhanceConfig.Gui g = enhance.config().gui();
        if (!g.permission().isEmpty() && !p.hasPermission(g.permission())) return true;
        return !enhance.config().restrictions().allows(p.getWorld().getName());
    }

    /**
     * /darkforest open 용: 제한되면 메시지를 보내고 false
     */
    public void tryOpen(Player p) {
        if (!enhanceApi.isActive()) {
            enhance.send(p, "disabled", enhance.placeholders(p, null, 0, 0, enhance.config().maxLevel(), null), 0);
            return;
        }
        if (isDenied(p)) {
            enhance.send(p, "gui-denied", enhance.placeholders(p, null, 0, 0, enhance.config().maxLevel(), null), 0);
            return;
        }
        open(p, null);
    }

    // 모루 열기 → 커스텀 GUI (gui.open-on-anvil: false 거나 제한된 경우에는 바닐라 모루)
    @EventHandler
    public void onAnvil(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player player)) return;
        if (e.getInventory().getType() != InventoryType.ANVIL) return;
        if (!enhance.config().gui().openOnAnvil() || isDenied(player)) return;
        e.setCancelled(true);
        Location block = e.getInventory().getLocation();
        Scheduler.runEntity(plugin, player, () -> open(player, block));
    }

    public void open(Player p) { open(p, null); }

    private void open(Player p, Location block) {
        EnhanceConfig.Gui g = enhance.config().gui();
        if (enhance.config().lore().refreshOnGuiOpen()) enhance.refreshInventory(p);

        Holder h = new Holder();
        h.block = block;
        h.targetSlot = g.targetSlot();
        h.infoSlot = g.info().slot();
        h.anvilSlot = g.anvil().slot();
        h.inv = TextUtil.createInventory(h, g.size(), title(p, g));

        TagResolver base = enhance.placeholders(p, null, 0, 0, enhance.config().maxLevel(), null);
        if (g.filler() != null) {
            ItemStack filler = build(g.filler(), base, Map.of());
            for (int i = 0; i < g.size(); i++) h.inv.setItem(i, filler);
        }
        for (EnhanceConfig.Deco d : g.decorations()) {
            ItemStack it = build(d.item(), base, Map.of());
            for (int slot : d.slots()) h.inv.setItem(slot, it);
        }
        h.base = h.inv.getContents().clone();
        refresh(h, p);
        p.openInventory(h.inv);
    }

    /**
     * 강화 창 제목. gui.design 이 켜져 있고 pack/ui/enhance/<name>.png 가 팩에 있으면 배경 글리프 + 제목,
     * 아니면 일반 제목 (리소스팩이 꺼져 있거나 에셋이 없으면 자동으로 일반 제목)
     */
    private Component title(Player p, EnhanceConfig.Gui g) {
        Component text = EnhanceEngine.mm(g.title());
        EnhanceConfig.Design d = g.design();
        if (!d.enable() || !darkforest.pack().enabled()) return text;
        if (d.onlyWithPack() && darkforest.pack().doesNotHavePack(p)) return text;
        Component bg = darkforest.pack().background("ui", "enhance/" + d.name(), d.xOffset());
        if (bg == null) return text;
        return Component.empty().append(bg).append(d.showTitle() ? text : Component.empty());
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null) return;

        // GUI 칸 클릭: 강화 버튼(아이템 / 모루 아이콘 / 안내 아이콘)이면 강화
        if (e.getClickedInventory() == e.getView().getTopInventory()) {
            if (h.sourceSlot >= 0 && isEnhanceButton(h, e.getSlot())) enhance(p, h);
            return;
        }

        // 내 인벤토리 클릭: 복제해서 강화 칸에 올림
        ItemStack clicked = e.getCurrentItem();
        if (!enhance.isEnhanceable(clicked)) {
            enhance.send(p, "not-enhanceable", enhance.placeholders(p, clicked, 0, 0, enhance.config().maxLevel(), null), 0);
            enhance.play(p, "invalid");
            return;
        }
        h.sourceSlot = e.getSlot();
        h.sourceType = Objects.requireNonNull(clicked).getType();
        h.sourceSnapshot = clicked.clone();
        refresh(h, p);
        enhance.play(p, "select");
    }

    private boolean isEnhanceButton(Holder h, int slot) {
        EnhanceConfig.Gui g = enhance.config().gui();
        if (slot == h.targetSlot && g.targetClickEnhance()) return true;
        if (slot == h.anvilSlot && g.anvil().enabled() && g.anvil().clickEnhance()) return true;
        return slot == h.infoSlot && g.info().enabled() && g.info().clickEnhance();
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { lastClick.remove(e.getPlayer().getUniqueId()); }

    // ------------------------------------------------------------ 강화
    private void enhance(Player p, Holder h) {
        // 연타 방지
        int cd = enhance.config().gui().clickCooldown();
        int now = Scheduler.currentTick();
        if (cd > 0 && now < lastClick.getOrDefault(p.getUniqueId(), 0)) return;
        lastClick.put(p.getUniqueId(), now + cd);

        ItemStack real = p.getInventory().getItem(h.sourceSlot);
        EnhanceConfig.Rule rule = enhance.ruleOf(real);
        if (isSourceInvalid(h, real, rule)) {
            enhance.send(p, "source-missing", enhance.placeholders(p, null, 0, 0, enhance.config().maxLevel(), null), 0);
            h.sourceSlot = -1;
            refresh(h, p);
            return;
        }

        int level = enhance.getLevel(real);
        int max = rule.maxLevel();
        if (level >= max) {
            enhance.send(p, "max-level", enhance.placeholders(p, real, level, level, max, null), level);
            enhance.play(p, "max");
            return;
        }

        int target = level + 1;
        EnhanceChance chance = enhance.chance(rule, target);

        // 다른 플러그인이 강화를 막거나 확률을 바꿀 수 있음
        EnhanceEvent pre = new EnhanceEvent(p, real, rule, level, target, chance);
        Bukkit.getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            if (pre.getCancelMessage() != null) TextUtil.send(p, pre.getCancelMessage());
            return;
        }
        chance = enhanceChance(pre.getChance());

        // 강화 비용 확인 / 차감 (시도 시 먼저 차감하고, 결과에 따라 환급)
        List<CostSpec> costs = enhance.costs().costsFor(rule, target);
        CostContext cctx = new CostContext(p, real, h.sourceSlot, rule.name(), level, target);
        if (!costs.isEmpty()) {
            List<CostSpec> missing = CostService.missing(costs, cctx);
            if (!missing.isEmpty()) {
                TagResolver res = TagResolver.resolver(
                        enhance.placeholders(p, real, level, level, max, chance),
                        Placeholder.component("missing", CostService.describe(missing)));
                enhance.send(p, "not-enough-cost", res, level);
                enhance.play(p, "no-cost");
                refresh(h, p);
                return;
            }
            if (!CostService.tryCharge(costs, cctx)) {
                enhance.send(p, "cost-failed", enhance.placeholders(p, real, level, level, max, chance), level);
                enhance.play(p, "no-cost");
                refresh(h, p);
                return;
            }
        }

        int sourceSlot = h.sourceSlot;
        ItemStack original = real.clone();
        EnhanceResult result;
        CostConfig.Protection protection = null;
        String blockedKey = null;
        ItemStack snapshot;
        int resultLevel = level;
        try {
            result = EnhanceEngine.roll(chance);
            if (result == EnhanceResult.DOWN && level == 0) result = EnhanceResult.FAIL; // 0강은 더 내려갈 곳이 없음

            // 보호 아이템: 파괴/하락이 나오면 보유 중인 보호 아이템을 소모하고 실패(유지)로 바꿈
            if (result == EnhanceResult.DESTROY || result == EnhanceResult.DOWN) {
                CostConfig.Protection pr = ProtectionService.availableProtection(enhance, rule, target, EnhanceEngine.key(result), cctx);
                if (pr != null && ProtectionService.consumeProtection(enhance, pr, cctx)) {
                    protection = pr;
                    blockedKey = EnhanceEngine.key(result);
                    result = EnhanceResult.FAIL;
                }
            }

            snapshot = real.clone();   // 이벤트/메시지/기록용
            switch (result) {
                case SUCCESS -> {
                    enhance.setLevel(real, target);
                    if (target >= max) enhance.onMaxLevel(p, real, target, max, h.block);   // 전설 메시지 / 이름 변경
                    p.getInventory().setItem(h.sourceSlot, real);
                    h.sourceSnapshot = real.clone();
                    resultLevel = target;
                }
                case DOWN -> {
                    resultLevel = level - 1;
                    enhance.setLevel(real, resultLevel);
                    p.getInventory().setItem(h.sourceSlot, real);
                    h.sourceSnapshot = real.clone();
                }
                case DESTROY -> {
                    p.getInventory().setItem(h.sourceSlot, null);
                    h.sourceSlot = -1;
                }
                case FAIL -> { }
            }
        } catch (RuntimeException | LinkageError error) {
            p.getInventory().setItem(sourceSlot, original);
            h.sourceSlot = sourceSlot;
            h.sourceSnapshot = original.clone();
            if (protection != null) darkforest.enhanceEngine().costs().items().give(p, protection.item(), protection.amount());
            CostService.refund(costs, cctx, 100);
            p.getServer().getLogger().warning("강화 결과 적용에 실패해 비용을 환급했습니다: " + error.getMessage());
            refresh(h, p);
            return;
        }

        CostService.refund(costs, cctx, enhance.costs().refundPercent(EnhanceEngine.key(result)));

        TagResolver resultRes = enhance.placeholders(p, snapshot, resultLevel, level, max, chance);
        if (protection != null) {
            TagResolver pr = TagResolver.resolver(resultRes,
                    Placeholder.parsed("protection", protection.name()),
                    Placeholder.unparsed("blocked", enhance.costs().lines().protectNames().getOrDefault(blockedKey, blockedKey)));
            enhance.send(p, "protected", pr, resultLevel);
            enhance.play(p, "protect");
            enhance.playEffect(p, "protect", h.block);
        } else {
            enhance.send(p, enhance.messageKey(result, chance), resultRes, resultLevel);
            enhance.play(p, EnhanceEngine.key(result));
            enhance.playEffect(p, EnhanceEngine.key(result), h.block);
        }

        enhance.logEnhance(p, snapshot, level, resultLevel, result, protection != null);
        enhance.debug(p.getName() + " " + snapshot.getType() + " " + level + " -> " + resultLevel + " " + result + (protection != null ? " (protected by " + protection.id() + ")" : ""));
        Bukkit.getPluginManager().callEvent(new EnhancedEvent(p, snapshot, rule, level, resultLevel, result, protection != null));
        refresh(h, p);
    }


    static EnhanceChance enhanceChance(EnhanceChance chance) {
        double success = clampChance(chance.success());
        double down = clampChance(chance.down());
        double destroy = clampChance(chance.destroy());
        double total = success + down + destroy;
        if (total > 100) {
            double scale = 100 / total;
            success *= scale;
            down *= scale;
            destroy *= scale;
        }
        return new EnhanceChance(success, down, destroy,
                clampChance(chance.downOnFail()), clampChance(chance.destroyOnFail()));
    }

    private static double clampChance(double chance) {
        return Double.isFinite(chance) ? Math.clamp(chance, 0, 100) : 0;
    }

    /** 선택한 원본이 아직 같은 아이템인지 (재질, 그룹, 내용) */
    private boolean isSourceInvalid(Holder h, ItemStack real, EnhanceConfig.Rule rule) {
        return real == null || rule == null || real.getType() != h.sourceType || h.sourceSnapshot == null || !real.isSimilar(h.sourceSnapshot);
    }

    // ------------------------------------------------------------ 화면 갱신
    /** 강화 칸에는 항상 "원본의 복제본 + 강화 정보 lore" 만 표시 (원본에는 아무것도 쓰지 않음) */
    private void refresh(Holder h, Player p) {
        EnhanceConfig.Gui g = enhance.config().gui();
        ItemStack real = h.sourceSlot >= 0 ? p.getInventory().getItem(h.sourceSlot) : null;
        EnhanceConfig.Rule rule = enhance.ruleOf(real);

        if (isSourceInvalid(h, real, rule)) {
            h.sourceSlot = -1;
            TagResolver base = enhance.placeholders(p, null, 0, 0, enhance.config().maxLevel(), null);
            h.inv.setItem(h.targetSlot, g.targetEmpty() != null ? build(g.targetEmpty(), base, Map.of()) : null);
            panel(h, g.info(), h.infoSlot, g.info().empty(), base, Map.of());
            panel(h, g.anvil(), h.anvilSlot, g.anvil().empty(), base, Map.of());
            return;
        }

        int lv = enhance.getLevel(real);
        int max = rule.maxLevel();
        boolean maxed = lv >= max;
        EnhanceChance chance = maxed ? null : enhance.chance(rule, lv + 1);
        TagResolver res = enhance.placeholders(p, real, lv, lv, max, chance);
        Map<String, List<Component>> blocks = maxed ? Map.of() : blocks(p, h, real, rule, lv, max, chance);

        ItemStack display = real.clone();
        EnhanceConfig.TargetInfo ti = enhance.config().gui().targetInfo();
        if (ti.enabled()) appendInfo(display, expand(maxed ? ti.maxLines() : ti.lines(), res, blocks), ti);
        h.inv.setItem(h.targetSlot, display);

        panel(h, g.info(), h.infoSlot, maxed ? g.info().max() : g.info().ready(), res, blocks);
        panel(h, g.anvil(), h.anvilSlot, maxed ? g.anvil().max() : g.anvil().ready(), res, blocks);
    }

    /** <chances> <costs> <stats> <skills> <protections> 로 확장될 줄들 */
    private Map<String, List<Component>> blocks(Player p, Holder h, ItemStack real, EnhanceConfig.Rule rule, int lv, int max, EnhanceChance chance) {
        Map<String, List<Component>> m = new HashMap<>();
        List<CostSpec> costs = enhance.costs().costsFor(rule, lv + 1);
        CostContext cctx = new CostContext(p, real, h.sourceSlot, rule.name(), lv, lv + 1);
        m.put("chances", PreviewRenderer.chanceLines(enhance, chance, lv, max));
        m.put("costs", CostService.lines(costs, cctx, enhance.costs().lines().base()));
        m.put("stats", PreviewRenderer.statLines(enhance, rule, lv, real));
        m.put("skills", PreviewRenderer.skillLines(enhance, rule, lv, real));
        m.put("protections", ProtectionService.protectionLines(enhance, rule, lv + 1, chance, cctx));
        return m;
    }

    private void panel(Holder h, EnhanceConfig.Panel pn, int slot, ConfigItem gi, TagResolver res, Map<String, List<Component>> blocks) {
        if (!pn.enabled()) return;
        h.inv.setItem(slot, gi != null ? build(gi, res, blocks) : h.base[slot]);
    }

    private static void appendInfo(ItemStack item, List<Component> info, EnhanceConfig.TargetInfo ti) {
        if (info.isEmpty()) return;
        ItemUtil.editMeta(item, meta -> {
            List<Component> lore = meta.hasLore() ? new ArrayList<>(TextUtil.lore(meta)) : new ArrayList<>();
            boolean sep = !ti.separator().isEmpty() && !lore.isEmpty();
            if (ti.top()) {
                List<Component> block = new ArrayList<>(info);
                if (sep) block.add(EnhanceEngine.mm(ti.separator()));
                lore.addAll(0, block);
            } else {
                if (sep) lore.add(EnhanceEngine.mm(ti.separator()));
                lore.addAll(info);
            }
            TextUtil.lore(meta, lore);
        });
    }

    /** 일반 줄은 템플릿으로 파싱하고, 토큰 줄(<costs> 등)은 블록으로 확장 (내용이 없으면 그 줄을 지움) */
    private static List<Component> expand(List<String> lines, TagResolver res, Map<String, List<Component>> blocks) {
        List<Component> out = new ArrayList<>();
        for (String l : lines) {
            String t = l.trim();
            if (t.length() > 2 && t.charAt(0) == '<' && t.charAt(t.length() - 1) == '>') {
                String name = t.substring(1, t.length() - 1);
                List<Component> b = blocks.get(name);
                if (b != null) {
                    out.addAll(b);
                    continue;
                }
                if (TOKENS.contains(name)) continue;
            }
            out.add(EnhanceEngine.mm(l, res));
        }
        return out;
    }

    private ItemStack build(ConfigItem gi, TagResolver res, Map<String, List<Component>> blocks) {
        Component displayName = gi.name() == null ? null : EnhanceEngine.mm(gi.name(), res);
        List<Component> displayLore = gi.lore().isEmpty() ? List.of() : expand(gi.lore(), res, blocks);
        ItemStack it = new ItemStack(gi.material());
        ItemUtil.editMeta(it, meta -> {
            if (displayName != null) TextUtil.displayName(meta, displayName);
            if (!displayLore.isEmpty()) TextUtil.lore(meta, displayLore);
            if (gi.hideTooltip()) ItemUtil.setHideTooltip(meta, true);
        });
        return it;
    }
}
