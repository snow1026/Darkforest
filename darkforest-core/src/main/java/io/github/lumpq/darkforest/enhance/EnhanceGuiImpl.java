package io.github.lumpq.darkforest.enhance;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.common.cost.CostContext;
import io.github.lumpq.darkforest.common.cost.CostService;
import io.github.lumpq.darkforest.common.cost.CostSpec;
import io.github.lumpq.darkforest.common.gui.ConfigItem;
import io.github.lumpq.darkforest.enhance.api.EnhanceApiEngine;
import io.github.lumpq.darkforest.enhance.api.EnhanceChance;
import io.github.lumpq.darkforest.enhance.api.EnhanceResult;
import io.github.lumpq.darkforest.enhance.api.event.EnhanceEvent;
import io.github.lumpq.darkforest.enhance.api.event.EnhancedEvent;
import io.github.lumpq.darkforest.enhance.cost.CostConfig;
import io.github.lumpq.darkforest.enhance.cost.ProtectionService;
import io.github.lumpq.darkforest.enhance.lore.PreviewRenderer;
import io.github.lumpq.darkforest.pack.Pack;
import io.github.lumpq.darkforest.scheduler.Schedular;
import io.github.lumpq.darkforest.util.ItemUtil;
import io.github.lumpq.darkforest.util.TextUtil;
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
public class EnhanceGuiImpl implements Listener {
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
        if (!EnhanceApiEngine.isActive()) return true;   // config.yml enhance.enabled: false
        EnhanceConfig.Gui g = Enhance.config().gui();
        if (!g.permission().isEmpty() && !p.hasPermission(g.permission())) return true;
        return !Enhance.config().restrictions().allows(p.getWorld().getName());
    }

    /**
     * /darkforest open 용: 제한되면 메시지를 보내고 false
     */
    public void tryOpen(Player p) {
        if (!EnhanceApiEngine.isActive()) {
            Enhance.send(p, "disabled", Enhance.placeholders(p, null, 0, 0, Enhance.config().maxLevel(), null), 0);
            return;
        }
        if (isDenied(p)) {
            Enhance.send(p, "gui-denied", Enhance.placeholders(p, null, 0, 0, Enhance.config().maxLevel(), null), 0);
            return;
        }
        open(p, null);
    }

    // 모루 열기 → 커스텀 GUI (gui.open-on-anvil: false 거나 제한된 경우에는 바닐라 모루)
    @EventHandler
    public void onAnvil(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player player)) return;
        if (e.getInventory().getType() != InventoryType.ANVIL) return;
        if (!Enhance.config().gui().openOnAnvil() || isDenied(player)) return;
        e.setCancelled(true);
        Location block = e.getInventory().getLocation();
        Schedular.runEntity(player, () -> open(player, block));
    }

    public void open(Player p) { open(p, null); }

    private void open(Player p, Location block) {
        EnhanceConfig.Gui g = Enhance.config().gui();
        if (Enhance.config().lore().refreshOnGuiOpen()) Enhance.refreshInventory(p);

        Holder h = new Holder();
        h.block = block;
        h.targetSlot = g.targetSlot();
        h.infoSlot = g.info().slot();
        h.anvilSlot = g.anvil().slot();
        h.inv = TextUtil.createInventory(h, g.size(), title(p, g));

        TagResolver base = Enhance.placeholders(p, null, 0, 0, Enhance.config().maxLevel(), null);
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
        Component text = Enhance.mm(g.title());
        EnhanceConfig.Design d = g.design();
        if (!d.enable() || !Pack.enabled()) return text;
        if (d.onlyWithPack() && Pack.doesNotHavePack(p)) return text;
        Component bg = Pack.background("ui", "enhance/" + d.name(), d.xOffset());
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
        if (!Enhance.isEnhanceable(clicked)) {
            Enhance.send(p, "not-enhanceable", Enhance.placeholders(p, clicked, 0, 0, Enhance.config().maxLevel(), null), 0);
            Enhance.play(p, "invalid");
            return;
        }
        h.sourceSlot = e.getSlot();
        h.sourceType = Objects.requireNonNull(clicked).getType();
        h.sourceSnapshot = clicked.clone();
        refresh(h, p);
        Enhance.play(p, "select");
    }

    private boolean isEnhanceButton(Holder h, int slot) {
        EnhanceConfig.Gui g = Enhance.config().gui();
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
        int cd = Enhance.config().gui().clickCooldown();
        int now = Schedular.currentTick();
        if (cd > 0 && now < lastClick.getOrDefault(p.getUniqueId(), 0)) return;
        lastClick.put(p.getUniqueId(), now + cd);

        ItemStack real = p.getInventory().getItem(h.sourceSlot);
        EnhanceConfig.Rule rule = Enhance.ruleOf(real);
        if (isSourceInvalid(h, real, rule)) {
            Enhance.send(p, "source-missing", Enhance.placeholders(p, null, 0, 0, Enhance.config().maxLevel(), null), 0);
            h.sourceSlot = -1;
            refresh(h, p);
            return;
        }

        int level = Enhance.getLevel(real);
        int max = rule.maxLevel();
        if (level >= max) {
            Enhance.send(p, "max-level", Enhance.placeholders(p, real, level, level, max, null), level);
            Enhance.play(p, "max");
            return;
        }

        int target = level + 1;
        EnhanceConfig.Chance chance = Enhance.chance(rule, target);

        // 다른 플러그인이 강화를 막거나 확률을 바꿀 수 있음
        EnhanceEvent pre = new EnhanceEvent(p, real, EnhanceApiEngine.toApiRule(rule), level, target, apiChance(chance));
        Bukkit.getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            if (pre.getCancelMessage() != null) TextUtil.send(p, pre.getCancelMessage());
            return;
        }
        chance = enhanceChance(pre.getChance());

        // 강화 비용 확인 / 차감 (시도 시 먼저 차감하고, 결과에 따라 환급)
        List<CostSpec> costs = Enhance.costs().costsFor(rule, target);
        CostContext cctx = new CostContext(p, real, h.sourceSlot, rule.name(), level, target);
        if (!costs.isEmpty()) {
            List<CostSpec> missing = CostService.missing(costs, cctx);
            if (!missing.isEmpty()) {
                TagResolver res = TagResolver.resolver(
                        Enhance.placeholders(p, real, level, level, max, chance),
                        Placeholder.component("missing", CostService.describe(missing)));
                Enhance.send(p, "not-enough-cost", res, level);
                Enhance.play(p, "no-cost");
                refresh(h, p);
                return;
            }
            if (CostService.chargeAll(costs, cctx)) {
                Enhance.send(p, "cost-failed", Enhance.placeholders(p, real, level, level, max, chance), level);
                Enhance.play(p, "no-cost");
                refresh(h, p);
                return;
            }
        }

        Enhance.Result result = Enhance.roll(chance);
        if (result == Enhance.Result.DOWN && level == 0) result = Enhance.Result.FAIL; // 0강은 더 내려갈 곳이 없음

        // 보호 아이템: 파괴/하락이 나오면 보유 중인 보호 아이템을 소모하고 실패(유지)로 바꿈
        CostConfig.Protection protection = null;
        String blockedKey = null;
        if (result == Enhance.Result.DESTROY || result == Enhance.Result.DOWN) {
            CostConfig.Protection pr = ProtectionService.availableProtection(rule, target, result.key(), cctx);
            if (pr != null && ProtectionService.consumeProtection(pr, cctx)) {
                protection = pr;
                blockedKey = result.key();
                result = Enhance.Result.FAIL;
            }
        }

        ItemStack snapshot = real.clone();   // 이벤트/메시지/기록용
        int resultLevel = level;
        switch (result) {
            case SUCCESS -> {
                Enhance.setLevel(real, target);
                if (target >= max) Enhance.onMaxLevel(p, real, target, max, h.block);   // 전설 메시지 / 이름 변경
                p.getInventory().setItem(h.sourceSlot, real);
                h.sourceSnapshot = real.clone();
                resultLevel = target;
            }
            case DOWN -> {
                resultLevel = level - 1;
                Enhance.setLevel(real, resultLevel);
                p.getInventory().setItem(h.sourceSlot, real);
                h.sourceSnapshot = real.clone();
            }
            case DESTROY -> {
                p.getInventory().setItem(h.sourceSlot, null);
                h.sourceSlot = -1;
            }
            case FAIL -> { }
        }

        CostService.refund(costs, cctx, Enhance.costs().refundPercent(result.key()));

        TagResolver resultRes = Enhance.placeholders(p, snapshot, resultLevel, level, max, chance);
        if (protection != null) {
            TagResolver pr = TagResolver.resolver(resultRes,
                    Placeholder.parsed("protection", protection.name()),
                    Placeholder.unparsed("blocked", Enhance.costs().lines().protectNames().getOrDefault(blockedKey, blockedKey)));
            Enhance.send(p, "protected", pr, resultLevel);
            Enhance.play(p, "protect");
            Enhance.playEffect(p, "protect", h.block);
        } else {
            Enhance.send(p, Enhance.messageKey(result, chance), resultRes, resultLevel);
            Enhance.play(p, result.key());
            Enhance.playEffect(p, result.key(), h.block);
        }

        Enhance.logEnhance(p, snapshot, level, resultLevel, result, protection != null);
        Enhance.debug(p.getName() + " " + snapshot.getType() + " " + level + " -> " + resultLevel + " " + result + (protection != null ? " (protected by " + protection.id() + ")" : ""));
        Bukkit.getPluginManager().callEvent(new EnhancedEvent(p, snapshot, EnhanceApiEngine.toApiRule(rule), level, resultLevel, EnhanceResult.valueOf(result.name()), protection != null));
        refresh(h, p);
    }


    private static EnhanceChance apiChance(EnhanceConfig.Chance chance) {
        return new EnhanceChance(chance.success(), chance.down(), chance.destroy(), chance.downOnFail(), chance.destroyOnFail());
    }

    private static EnhanceConfig.Chance enhanceChance(EnhanceChance chance) {
        return new EnhanceConfig.Chance(chance.success(), chance.down(), chance.destroy(), chance.downOnFail(), chance.destroyOnFail());
    }

    /** 선택한 원본이 아직 같은 아이템인지 (재질, 그룹, 내용) */
    private boolean isSourceInvalid(Holder h, ItemStack real, EnhanceConfig.Rule rule) {
        return real == null || rule == null || real.getType() != h.sourceType || h.sourceSnapshot == null || !real.isSimilar(h.sourceSnapshot);
    }

    // ------------------------------------------------------------ 화면 갱신
    /** 강화 칸에는 항상 "원본의 복제본 + 강화 정보 lore" 만 표시 (원본에는 아무것도 쓰지 않음) */
    private void refresh(Holder h, Player p) {
        EnhanceConfig.Gui g = Enhance.config().gui();
        ItemStack real = h.sourceSlot >= 0 ? p.getInventory().getItem(h.sourceSlot) : null;
        EnhanceConfig.Rule rule = Enhance.ruleOf(real);

        if (isSourceInvalid(h, real, rule)) {
            h.sourceSlot = -1;
            TagResolver base = Enhance.placeholders(p, null, 0, 0, Enhance.config().maxLevel(), null);
            h.inv.setItem(h.targetSlot, g.targetEmpty() != null ? build(g.targetEmpty(), base, Map.of()) : null);
            panel(h, g.info(), h.infoSlot, g.info().empty(), base, Map.of());
            panel(h, g.anvil(), h.anvilSlot, g.anvil().empty(), base, Map.of());
            return;
        }

        int lv = Enhance.getLevel(real);
        int max = rule.maxLevel();
        boolean maxed = lv >= max;
        EnhanceConfig.Chance chance = maxed ? null : Enhance.chance(rule, lv + 1);
        TagResolver res = Enhance.placeholders(p, real, lv, lv, max, chance);
        Map<String, List<Component>> blocks = maxed ? Map.of() : blocks(p, h, real, rule, lv, max, chance);

        ItemStack display = real.clone();
        EnhanceConfig.TargetInfo ti = Enhance.config().gui().targetInfo();
        if (ti.enabled()) appendInfo(display, expand(maxed ? ti.maxLines() : ti.lines(), res, blocks), ti);
        h.inv.setItem(h.targetSlot, display);

        panel(h, g.info(), h.infoSlot, maxed ? g.info().max() : g.info().ready(), res, blocks);
        panel(h, g.anvil(), h.anvilSlot, maxed ? g.anvil().max() : g.anvil().ready(), res, blocks);
    }

    /** <chances> <costs> <stats> <skills> <protections> 로 확장될 줄들 */
    private Map<String, List<Component>> blocks(Player p, Holder h, ItemStack real, EnhanceConfig.Rule rule, int lv, int max, EnhanceConfig.Chance chance) {
        Map<String, List<Component>> m = new HashMap<>();
        List<CostSpec> costs = Enhance.costs().costsFor(rule, lv + 1);
        CostContext cctx = new CostContext(p, real, h.sourceSlot, rule.name(), lv, lv + 1);
        m.put("chances", PreviewRenderer.chanceLines(chance, lv, max));
        m.put("costs", CostService.lines(costs, cctx, Enhance.costs().lines().base()));
        m.put("stats", PreviewRenderer.statLines(rule, lv, real));
        m.put("skills", PreviewRenderer.skillLines(rule, lv, real));
        m.put("protections", ProtectionService.protectionLines(rule, lv + 1, chance, cctx));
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
                if (sep) block.add(Enhance.mm(ti.separator()));
                lore.addAll(0, block);
            } else {
                if (sep) lore.add(Enhance.mm(ti.separator()));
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
            out.add(Enhance.mm(l, res));
        }
        return out;
    }

    private static ItemStack build(ConfigItem gi, TagResolver res, Map<String, List<Component>> blocks) {
        ItemStack it = new ItemStack(gi.material());
        ItemUtil.editMeta(it, meta -> {
            if (gi.name() != null) TextUtil.displayName(meta, Enhance.mm(gi.name(), res));
            if (!gi.lore().isEmpty()) TextUtil.lore(meta, expand(gi.lore(), res, blocks));
            if (gi.hideTooltip()) hideTooltip(meta);
        });
        return it;
    }

    private static boolean hideTooltipWarned;

    /** 툴팁 숨김 (ItemMeta#setHideTooltip). 서버 버전에 메서드가 없으면 한 번만 경고하고 무시 */
    private static void hideTooltip(ItemMeta meta) {
        if (ItemUtil.setHideTooltip(meta, true)) return;
        if (!hideTooltipWarned) {
            hideTooltipWarned = true;
            Darkforest.darkforest.getLogger().warning("[Darkforest] 이 서버 버전에서는 hide-tooltip 을 지원하지 않아 무시합니다.");
        }
    }
}
