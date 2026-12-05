package io.github.lumpq.darkforest.force;

import io.github.lumpq.darkforest.force.cost.CostConfig;
import io.github.lumpq.darkforest.force.cost.CostContext;
import io.github.lumpq.darkforest.force.cost.CostService;
import io.github.lumpq.darkforest.force.lore.PreviewRenderer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public class ForceGui implements Listener {
    /** lore 에서 한 줄 전체가 이 토큰이면 해당 블록으로 확장됨 */
    private static final Set<String> TOKENS = Set.of("chances", "costs", "stats", "skills");

    private final Plugin plugin;

    public ForceGui(Plugin plugin) { this.plugin = plugin; }

    public static final class Holder implements InventoryHolder {
        private Inventory inv;
        int targetSlot;
        int infoSlot;
        int anvilSlot;
        int sourceSlot = -1;          // 플레이어 인벤토리 상 원본 위치
        Material sourceType = null;
        ItemStack[] base = new ItemStack[0];   // 바닥(필러/장식)만 그려진 상태 - 아이콘을 지울 때 복원용
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    // 모루 열기 → 커스텀 GUI (gui.open-on-anvil: false 면 바닐라 모루)
    @EventHandler
    public void onAnvil(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player player)) return;
        if (e.getInventory().getType() != InventoryType.ANVIL) return;
        if (!Force.config().gui().openOnAnvil()) return;
        e.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> open(player));
    }

    public void open(Player p) {
        ForceConfig.Gui g = Force.config().gui();
        if (Force.config().lore().refreshOnGuiOpen()) Force.refreshInventory(p);

        Holder h = new Holder();
        h.targetSlot = g.targetSlot();
        h.infoSlot = g.info().slot();
        h.anvilSlot = g.anvil().slot();
        h.inv = Bukkit.createInventory(h, g.size(), Force.mm(g.title()));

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

    // 강화
    private void enhance(Player p, Holder h) {
        ItemStack real = p.getInventory().getItem(h.sourceSlot);
        ForceConfig.Rule rule = Force.ruleOf(real);
        if (real == null || real.getType() != h.sourceType || rule == null) {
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

        // 강화 비용 확인 / 차감 (시도 시 먼저 차감하고, 결과에 따라 환급)
        List<CostConfig.CostSpec> costs = Force.costs().costsFor(rule, target);
        CostContext cctx = new CostContext(p, real, h.sourceSlot, rule, level, target);
        if (!costs.isEmpty()) {
            List<CostConfig.CostSpec> missing = CostService.missing(costs, cctx);
            if (!missing.isEmpty()) {
                TagResolver res = TagResolver.resolver(
                        Force.placeholders(p, real, level, level, max, chance),
                        Placeholder.component("missing", CostService.describe(missing)));
                Force.send(p, "not-enough-cost", res, level);
                Force.play(p, "no-cost");
                refresh(h, p);
                return;
            }
            if (!CostService.charge(costs, cctx)) {
                Force.send(p, "cost-failed", Force.placeholders(p, real, level, level, max, chance), level);
                Force.play(p, "no-cost");
                refresh(h, p);
                return;
            }
        }

        Force.Result result = Force.roll(chance);
        if (result == Force.Result.DOWN && level == 0) result = Force.Result.FAIL; // 0강은 더 내려갈 곳이 없음

        ItemStack snapshot = real.clone();   // 파괴 시 메시지용
        int resultLevel = level;
        switch (result) {
            case SUCCESS -> {
                Force.setLevel(real, target);
                if (target >= max) Force.onMaxLevel(p, real, target, max);   // 전설 메시지 / 이름 변경
                p.getInventory().setItem(h.sourceSlot, real);
                resultLevel = target;
            }
            case DOWN -> {
                resultLevel = level - 1;
                Force.setLevel(real, resultLevel);
                p.getInventory().setItem(h.sourceSlot, real);
            }
            case DESTROY -> {
                p.getInventory().setItem(h.sourceSlot, null);
                h.sourceSlot = -1;
            }
            case FAIL -> { }
        }

        CostService.refund(costs, cctx, Force.costs().refundPercent(result.key()));
        Force.send(p, result.key(), Force.placeholders(p, snapshot, resultLevel, level, max, chance), resultLevel);
        Force.play(p, result.key());
        refresh(h, p);
    }

    // 화면 갱신: 강화 칸에는 항상 "원본의 복제본 + 강화 정보 lore" 만 표시 (원본에는 아무것도 쓰지 않음)
    private void refresh(Holder h, Player p) {
        ForceConfig.Gui g = Force.config().gui();
        ItemStack real = h.sourceSlot >= 0 ? p.getInventory().getItem(h.sourceSlot) : null;
        ForceConfig.Rule rule = Force.ruleOf(real);

        if (real == null || real.getType() != h.sourceType || rule == null) {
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

        // 강화 칸: 복제본에만 강화 정보 lore 를 붙임
        ItemStack display = real.clone();
        ForceConfig.TargetInfo ti = g.targetInfo();
        if (ti.enabled()) appendInfo(display, expand(maxed ? ti.maxLines() : ti.lines(), res, blocks), ti);
        h.inv.setItem(h.targetSlot, display);

        panel(h, g.info(), h.infoSlot, maxed ? g.info().max() : g.info().ready(), res, blocks);
        panel(h, g.anvil(), h.anvilSlot, maxed ? g.anvil().max() : g.anvil().ready(), res, blocks);
    }

    /** <chances> <costs> <stats> <skills> 로 확장될 줄들 */
    private Map<String, List<Component>> blocks(Player p, Holder h, ItemStack real, ForceConfig.Rule rule,
                                                int lv, int max, ForceConfig.Chance chance) {
        Map<String, List<Component>> m = new HashMap<>();
        List<CostConfig.CostSpec> costs = Force.costs().costsFor(rule, lv + 1);
        CostContext cctx = new CostContext(p, real, h.sourceSlot, rule, lv, lv + 1);
        m.put("chances", PreviewRenderer.chanceLines(chance, lv, max));
        m.put("costs", CostService.lines(costs, cctx));
        m.put("stats", PreviewRenderer.statLines(rule, lv, real));
        m.put("skills", PreviewRenderer.skillLines(rule, lv, real));
        return m;
    }

    private void panel(Holder h, ForceConfig.Panel pn, int slot, ForceConfig.GuiItem gi, TagResolver res,
                       Map<String, List<Component>> blocks) {
        if (!pn.enabled()) return;
        h.inv.setItem(slot, gi != null ? build(gi, res, blocks) : h.base[slot]);
    }

    private static void appendInfo(ItemStack item, List<Component> info, ForceConfig.TargetInfo ti) {
        if (info.isEmpty()) return;
        item.editMeta(meta -> {
            List<Component> lore = meta.hasLore() ? new ArrayList<>(Objects.requireNonNull(meta.lore())) : new ArrayList<>();
            boolean sep = !ti.separator().isEmpty() && !lore.isEmpty();
            if (ti.top()) {
                List<Component> block = new ArrayList<>(info);
                if (sep) block.add(Force.mm(ti.separator()));
                lore.addAll(0, block);
            } else {
                if (sep) lore.add(Force.mm(ti.separator()));
                lore.addAll(info);
            }
            meta.lore(lore);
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

    private static ItemStack build(ForceConfig.GuiItem gi, TagResolver res, Map<String, List<Component>> blocks) {
        ItemStack it = new ItemStack(gi.material());
        it.editMeta(meta -> {
            if (gi.name() != null) meta.displayName(Force.mm(gi.name(), res));
            if (!gi.lore().isEmpty()) meta.lore(expand(gi.lore(), res, blocks));
        });
        return it;
    }
}
