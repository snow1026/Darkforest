package io.github.lumpq.darkforest.force;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.common.cost.CostContext;
import io.github.lumpq.darkforest.common.cost.CostService;
import io.github.lumpq.darkforest.common.cost.CostSpec;
import io.github.lumpq.darkforest.common.gui.ConfigItem;
import io.github.lumpq.darkforest.force.api.ForceApiEngine;
import io.github.lumpq.darkforest.force.api.ForceChance;
import io.github.lumpq.darkforest.force.api.ForceResult;
import io.github.lumpq.darkforest.force.api.ForceRule;
import io.github.lumpq.darkforest.force.api.event.ForceEnhanceEvent;
import io.github.lumpq.darkforest.force.api.event.ForceEnhancedEvent;
import io.github.lumpq.darkforest.force.cost.CostConfig;
import io.github.lumpq.darkforest.force.cost.ProtectionService;
import io.github.lumpq.darkforest.force.lore.PreviewRenderer;
import io.github.lumpq.darkforest.pack.Pack;
import io.github.lumpq.darkforest.platform.PlatformItems;
import io.github.lumpq.darkforest.platform.PlatformScheduler;
import io.github.lumpq.darkforest.platform.PlatformText;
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
import org.jetbrains.annotations.NotNull;

import java.util.*;

/** 모루를 대체하는 강화 창 */
public class ForceGui implements Listener {
    /** lore 에서 한 줄 전체가 이 토큰이면 해당 블록으로 확장됨 */
    private static final Set<String> TOKENS = Set.of("chances", "costs", "stats", "skills", "protections");

    private final Map<UUID, Integer> lastClick = new HashMap<>();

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
        if (!ForceApiEngine.isActive()) return true;   // config.yml force.enabled: false
        ForceConfig.Gui g = Force.config().gui();
        if (!g.permission().isEmpty() && !p.hasPermission(g.permission())) return true;
        return !Force.config().restrictions().allows(p.getWorld().getName());
    }

    /**
     * /darkforest open 용: 제한되면 메시지를 보내고 false
     */
    public void tryOpen(Player p) {
        if (!ForceApiEngine.isActive()) {
            Force.send(p, "disabled", Force.placeholders(p, null, 0, 0, Force.config().maxLevel(), null), 0);
            return;
        }
        if (isDenied(p)) {
            Force.send(p, "gui-denied", Force.placeholders(p, null, 0, 0, Force.config().maxLevel(), null), 0);
            return;
        }
        open(p, null);
    }

    // 모루 열기 → 커스텀 GUI (gui.open-on-anvil: false 거나 제한된 경우에는 바닐라 모루)
    @EventHandler
    public void onAnvil(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player player)) return;
        if (e.getInventory().getType() != InventoryType.ANVIL) return;
        if (!Force.config().gui().openOnAnvil() || isDenied(player)) return;
        e.setCancelled(true);
        Location block = e.getInventory().getLocation();
        PlatformScheduler.runEntity(player, () -> open(player, block));
    }

    public void open(Player p) { open(p, null); }

    private void open(Player p, Location block) {
        ForceConfig.Gui g = Force.config().gui();
        if (Force.config().lore().refreshOnGuiOpen()) Force.refreshInventory(p);

        Holder h = new Holder();
        h.block = block;
        h.targetSlot = g.targetSlot();
        h.infoSlot = g.info().slot();
        h.anvilSlot = g.anvil().slot();
        h.inv = PlatformText.createInventory(h, g.size(), title(p, g));

        TagResolver base = Force.placeholders(p, null, 0, 0, Force.config().maxLevel(), null);
        if (g.filler() != null) {
            ItemStack filler = build(g.filler(), base, Map.of());
            for (int i = 0; i < g.size(); i++) h.inv.setItem(i, filler);
        }
        for (ForceConfig.Deco d : g.decorations()) {
            ItemStack it = build(d.item(), base, Map.of());
            for (int slot : d.slots()) h.inv.setItem(slot, it);
        }
        h.base = h.inv.getContents().clone();
        refresh(h, p);
        p.openInventory(h.inv);
    }

    /**
     * 강화 창 제목. gui.design 이 켜져 있고 pack/ui/force/<name>.png 가 팩에 있으면 배경 글리프 + 제목,
     * 아니면 일반 제목 (리소스팩이 꺼져 있거나 에셋이 없으면 자동으로 일반 제목)
     */
    private Component title(Player p, ForceConfig.Gui g) {
        Component text = Force.mm(g.title());
        ForceConfig.Design d = g.design();
        if (!d.enable() || !Pack.enabled()) return text;
        if (d.onlyWithPack() && Pack.doesNotHavePack(p)) return text;
        Component bg = Pack.background("ui", "force/" + d.name(), d.xOffset());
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
        if (!Force.isEnhanceable(clicked)) {
            Force.send(p, "not-enhanceable", Force.placeholders(p, clicked, 0, 0, Force.config().maxLevel(), null), 0);
            Force.play(p, "invalid");
            return;
        }
        h.sourceSlot = e.getSlot();
        h.sourceType = Objects.requireNonNull(clicked).getType();
        h.sourceSnapshot = clicked.clone();
        refresh(h, p);
        Force.play(p, "select");
    }

    private boolean isEnhanceButton(Holder h, int slot) {
        ForceConfig.Gui g = Force.config().gui();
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
        int cd = Force.config().gui().clickCooldown();
        int now = io.github.lumpq.darkforest.platform.PlatformScheduler.currentTick();
        if (cd > 0 && now < lastClick.getOrDefault(p.getUniqueId(), 0)) return;
        lastClick.put(p.getUniqueId(), now + cd);

        ItemStack real = p.getInventory().getItem(h.sourceSlot);
        ForceConfig.Rule rule = Force.ruleOf(real);
        if (isSourceInvalid(h, real, rule)) {
            Force.send(p, "source-missing", Force.placeholders(p, null, 0, 0, Force.config().maxLevel(), null), 0);
            h.sourceSlot = -1;
            refresh(h, p);
            return;
        }

        int level = Force.getLevel(real);
        int max = rule.maxLevel();
        if (level >= max) {
            Force.send(p, "max-level", Force.placeholders(p, real, level, level, max, null), level);
            Force.play(p, "max");
            return;
        }

        int target = level + 1;
        ForceConfig.Chance chance = Force.chance(rule, target);

        // 다른 플러그인이 강화를 막거나 확률을 바꿀 수 있음
        ForceEnhanceEvent pre = new ForceEnhanceEvent(p, real, ForceApiEngine.toApiRule(rule), level, target, apiChance(chance));
        Bukkit.getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            if (pre.getCancelMessage() != null) PlatformText.send(p, pre.getCancelMessage());
            return;
        }
        chance = forceChance(pre.getChance());

        // 강화 비용 확인 / 차감 (시도 시 먼저 차감하고, 결과에 따라 환급)
        List<CostSpec> costs = Force.costs().costsFor(rule, target);
        CostContext cctx = new CostContext(p, real, h.sourceSlot, rule.name(), level, target);
        if (!costs.isEmpty()) {
            List<CostSpec> missing = CostService.missing(costs, cctx);
            if (!missing.isEmpty()) {
                TagResolver res = TagResolver.resolver(
                        Force.placeholders(p, real, level, level, max, chance),
                        Placeholder.component("missing", CostService.describe(missing)));
                Force.send(p, "not-enough-cost", res, level);
                Force.play(p, "no-cost");
                refresh(h, p);
                return;
            }
            if (CostService.chargeAll(costs, cctx)) {
                Force.send(p, "cost-failed", Force.placeholders(p, real, level, level, max, chance), level);
                Force.play(p, "no-cost");
                refresh(h, p);
                return;
            }
        }

        Force.Result result = Force.roll(chance);
        if (result == Force.Result.DOWN && level == 0) result = Force.Result.FAIL; // 0강은 더 내려갈 곳이 없음

        // 보호 아이템: 파괴/하락이 나오면 보유 중인 보호 아이템을 소모하고 실패(유지)로 바꿈
        CostConfig.Protection protection = null;
        String blockedKey = null;
        if (result == Force.Result.DESTROY || result == Force.Result.DOWN) {
            CostConfig.Protection pr = ProtectionService.availableProtection(rule, target, result.key(), cctx);
            if (pr != null && ProtectionService.consumeProtection(pr, cctx)) {
                protection = pr;
                blockedKey = result.key();
                result = Force.Result.FAIL;
            }
        }

        ItemStack snapshot = real.clone();   // 이벤트/메시지/기록용
        int resultLevel = level;
        switch (result) {
            case SUCCESS -> {
                Force.setLevel(real, target);
                if (target >= max) Force.onMaxLevel(p, real, target, max, h.block);   // 전설 메시지 / 이름 변경
                p.getInventory().setItem(h.sourceSlot, real);
                h.sourceSnapshot = real.clone();
                resultLevel = target;
            }
            case DOWN -> {
                resultLevel = level - 1;
                Force.setLevel(real, resultLevel);
                p.getInventory().setItem(h.sourceSlot, real);
                h.sourceSnapshot = real.clone();
            }
            case DESTROY -> {
                p.getInventory().setItem(h.sourceSlot, null);
                h.sourceSlot = -1;
            }
            case FAIL -> { }
        }

        CostService.refund(costs, cctx, Force.costs().refundPercent(result.key()));

        TagResolver resultRes = Force.placeholders(p, snapshot, resultLevel, level, max, chance);
        if (protection != null) {
            TagResolver pr = TagResolver.resolver(resultRes,
                    Placeholder.parsed("protection", protection.name()),
                    Placeholder.unparsed("blocked", Force.costs().lines().protectNames().getOrDefault(blockedKey, blockedKey)));
            Force.send(p, "protected", pr, resultLevel);
            Force.play(p, "protect");
            Force.playEffect(p, "protect", h.block);
        } else {
            Force.send(p, Force.messageKey(result, chance), resultRes, resultLevel);
            Force.play(p, result.key());
            Force.playEffect(p, result.key(), h.block);
        }

        Force.logEnhance(p, snapshot, level, resultLevel, result, protection != null);
        Force.debug(p.getName() + " " + snapshot.getType() + " " + level + " -> " + resultLevel + " " + result
                + (protection != null ? " (protected by " + protection.id() + ")" : ""));
        Bukkit.getPluginManager().callEvent(
                new ForceEnhancedEvent(p, snapshot, ForceApiEngine.toApiRule(rule), level, resultLevel,
                        ForceResult.valueOf(result.name()), protection != null));
        refresh(h, p);
    }


    private static ForceChance apiChance(ForceConfig.Chance chance) {
        return new ForceChance(chance.success(), chance.down(), chance.destroy(),
                chance.downOnFail(), chance.destroyOnFail());
    }

    private static ForceConfig.Chance forceChance(ForceChance chance) {
        return new ForceConfig.Chance(chance.success(), chance.down(), chance.destroy(),
                chance.downOnFail(), chance.destroyOnFail());
    }

    /** 선택한 원본이 아직 같은 아이템인지 (재질, 그룹, 내용) */
    private boolean isSourceInvalid(Holder h, ItemStack real, ForceConfig.Rule rule) {
        return real == null || rule == null || real.getType() != h.sourceType
                || h.sourceSnapshot == null || !real.isSimilar(h.sourceSnapshot);
    }

    // ------------------------------------------------------------ 화면 갱신
    /** 강화 칸에는 항상 "원본의 복제본 + 강화 정보 lore" 만 표시 (원본에는 아무것도 쓰지 않음) */
    private void refresh(Holder h, Player p) {
        ForceConfig.Gui g = Force.config().gui();
        ItemStack real = h.sourceSlot >= 0 ? p.getInventory().getItem(h.sourceSlot) : null;
        ForceConfig.Rule rule = Force.ruleOf(real);

        if (isSourceInvalid(h, real, rule)) {
            h.sourceSlot = -1;
            TagResolver base = Force.placeholders(p, null, 0, 0, Force.config().maxLevel(), null);
            h.inv.setItem(h.targetSlot, g.targetEmpty() != null ? build(g.targetEmpty(), base, Map.of()) : null);
            panel(h, g.info(), h.infoSlot, g.info().empty(), base, Map.of());
            panel(h, g.anvil(), h.anvilSlot, g.anvil().empty(), base, Map.of());
            return;
        }

        int lv = Force.getLevel(real);
        int max = rule.maxLevel();
        boolean maxed = lv >= max;
        ForceConfig.Chance chance = maxed ? null : Force.chance(rule, lv + 1);
        TagResolver res = Force.placeholders(p, real, lv, lv, max, chance);
        Map<String, List<Component>> blocks = maxed ? Map.of() : blocks(p, h, real, rule, lv, max, chance);

        ItemStack display = real.clone();
        ForceConfig.TargetInfo ti = Force.config().gui().targetInfo();
        if (ti.enabled()) appendInfo(display, expand(maxed ? ti.maxLines() : ti.lines(), res, blocks), ti);
        h.inv.setItem(h.targetSlot, display);

        panel(h, g.info(), h.infoSlot, maxed ? g.info().max() : g.info().ready(), res, blocks);
        panel(h, g.anvil(), h.anvilSlot, maxed ? g.anvil().max() : g.anvil().ready(), res, blocks);
    }

    /** <chances> <costs> <stats> <skills> <protections> 로 확장될 줄들 */
    private Map<String, List<Component>> blocks(Player p, Holder h, ItemStack real, ForceConfig.Rule rule, int lv, int max, ForceConfig.Chance chance) {
        Map<String, List<Component>> m = new HashMap<>();
        List<CostSpec> costs = Force.costs().costsFor(rule, lv + 1);
        CostContext cctx = new CostContext(p, real, h.sourceSlot, rule.name(), lv, lv + 1);
        m.put("chances", PreviewRenderer.chanceLines(chance, lv, max));
        m.put("costs", CostService.lines(costs, cctx, Force.costs().lines().base()));
        m.put("stats", PreviewRenderer.statLines(rule, lv, real));
        m.put("skills", PreviewRenderer.skillLines(rule, lv, real));
        m.put("protections", ProtectionService.protectionLines(rule, lv + 1, chance, cctx));
        return m;
    }

    private void panel(Holder h, ForceConfig.Panel pn, int slot, ConfigItem gi, TagResolver res, Map<String, List<Component>> blocks) {
        if (!pn.enabled()) return;
        h.inv.setItem(slot, gi != null ? build(gi, res, blocks) : h.base[slot]);
    }

    private static void appendInfo(ItemStack item, List<Component> info, ForceConfig.TargetInfo ti) {
        if (info.isEmpty()) return;
        PlatformItems.editMeta(item, meta -> {
            List<Component> lore = meta.hasLore() ? new ArrayList<>(PlatformText.lore(meta)) : new ArrayList<>();
            boolean sep = !ti.separator().isEmpty() && !lore.isEmpty();
            if (ti.top()) {
                List<Component> block = new ArrayList<>(info);
                if (sep) block.add(Force.mm(ti.separator()));
                lore.addAll(0, block);
            } else {
                if (sep) lore.add(Force.mm(ti.separator()));
                lore.addAll(info);
            }
            PlatformText.lore(meta, lore);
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
            out.add(Force.mm(l, res));
        }
        return out;
    }

    private static ItemStack build(ConfigItem gi, TagResolver res, Map<String, List<Component>> blocks) {
        ItemStack it = new ItemStack(gi.material());
        PlatformItems.editMeta(it, meta -> {
            if (gi.name() != null) PlatformText.displayName(meta, Force.mm(gi.name(), res));
            if (!gi.lore().isEmpty()) PlatformText.lore(meta, expand(gi.lore(), res, blocks));
            if (gi.hideTooltip()) hideTooltip(meta);
        });
        return it;
    }

    private static boolean hideTooltipWarned;

    /** 툴팁 숨김 (ItemMeta#setHideTooltip). 서버 버전에 메서드가 없으면 한 번만 경고하고 무시 */
    private static void hideTooltip(ItemMeta meta) {
        try {
            ItemMeta.class.getMethod("setHideTooltip", boolean.class).invoke(meta, true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!hideTooltipWarned) {
                hideTooltipWarned = true;
                Darkforest.darkforest.getLogger().warning("[Darkforest] 이 서버 버전에서는 hide-tooltip 을 지원하지 않아 무시합니다.");
            }
        }
    }
}
