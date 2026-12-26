package io.github.lumpq.darkforest.core.rune;

import org.bukkit.Bukkit;
import io.github.lumpq.darkforest.rune.event.RuneEngravedEvent;
import io.github.lumpq.darkforest.rune.event.RuneEngraveEvent;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.gui.ConfigItem;
import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.snowlib.event.SnowEvents;
import io.github.lumpq.snowlib.gui.GuiSession;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** 룬을 장비에 새기는 창입니다. 새기기 전까지 장비와 룬은 플레이어 인벤토리에 그대로 있습니다. */
public final class RuneEngraver {
    private static final String ID = "darkforest-rune-engrave";
    private static final String VIEW = "view";
    private static final Set<String> TOKENS = Set.of("replace");

    private static final class View {
        int gear = -1;
        ItemStack snapshot;
        Rune rune;
        int frame;
    }

    private final DarkforestImpl darkforest;
    private final RuneService runes;
    private RuneAltar altar;

    public RuneEngraver(DarkforestImpl darkforest, RuneService runes) {
        this.darkforest = darkforest;
        this.runes = runes;
        SnowEvents.on(darkforest.plugin(), InventoryClickEvent.class, this::onInventoryClick);
    }

    /** 창에서 넘어갈 강화 창 */
    public void altar(RuneAltar value) { altar = value; }

    public boolean enabled() { return runes.enabled() && runes.config().getBoolean("engrave.enabled", true); }

    private ConfigurationSection menu() { return runes.config().getConfigurationSection("engrave.menu"); }

    private SnowItem icon(Player player, String path, Var vars, Map<String, List<String>> blocks) {
        ConfigItem item = ConfigItem.parse(menu().getConfigurationSection(path), Material.GRAY_STAINED_GLASS_PANE, darkforest.plugin().getLogger(), false, "runes.yml");
        return item == null ? SnowItem.of(Material.GRAY_STAINED_GLASS_PANE).name(" ") : item.build(vars, blocks, TOKENS, darkforest.textures().visibleTo(player));
    }

    /** 고른 장비가 아직 같은 아이템이면 그 장비 */
    private ItemStack gear(Player player, View view) {
        ItemStack real = view.gear < 0 ? null : player.getInventory().getItem(view.gear);
        return real != null && real.isSimilar(view.snapshot) ? real : null;
    }

    private Rune rune(Player player, View view) { return view.rune != null && runes.count(player, view.rune.id()) > 0 ? view.rune : null; }
    private boolean ready(Player player, View view) { return gear(player, view) != null && rune(player, view) != null; }

    // ------------------------------------------------------------ 창
    private String board(Player player, View view) {
        ConfigurationSection s = menu();
        if (!s.getBoolean("design.enable", true)) return null;
        return darkforest.textures().title(player, s.getString("design.name", "gui/rune_engrave") + view.frame, s.getInt("rows", 5), Map.of(), Map.of(), s.getBoolean("design.show-title", true) ? s.getString("title", "") : "");
    }

    private void animate(Player player, GuiSession session, View view) {
        Scheduler.runPlayerLater(darkforest.plugin(), player, () -> {
            if (player.getOpenInventory().getTopInventory().getHolder() != session) return; // 창을 닫음
            view.frame = (view.frame + 1) % RuneAltar.FRAMES;
            String board = board(player, view);
            if (board == null) return;
            session.title(board);
            animate(player, session, view);
        }, Math.clamp(runes.config().getInt("animation.interval-ticks", 3), 1, 20));
    }

    /** @param back 돌아가기 버튼이 여는 창 */
    public void open(Player player, Consumer<Player> back) {
        ConfigurationSection s = menu();
        runes.refresh(player);
        View view = new View();
        String board = board(player, view);
        boolean moving = board != null && runes.config().getBoolean("animation.enabled", true);
        SnowGui gui = SnowGui.of(darkforest.plugin(), board == null ? s.getString("title", "") : board).id(ID).rows(Math.clamp(s.getInt("rows", 5), 1, 6)).lockPlayerInventory().clickCooldown(4)
                .onOpen(session -> {
                    session.data().put(VIEW, view);
                    if (moving) Scheduler.runEntity(darkforest.plugin(), player, () -> animate(player, session, view));
                });
        if (board == null && s.getBoolean("filler.enabled", true)) gui.fill(icon(player, "filler", Var.all(), Map.of()));
        gui.dynamic(s.getInt("gear-slot", 11), viewer -> {
            ItemStack gear = gear(viewer, view);
            if (gear == null) return icon(viewer, "gear-empty", Var.all(), Map.of());
            Rune own = runes.engravedRune(gear);
            if (own == null || runes.config().getStringList("engrave.lore").contains("<effects>")) return SnowItem.of(gear.clone());
            List<String> lore = ItemUtil.lore(gear.getItemMeta()); // 장비에는 기술 이름만 적혀 있으므로 자세한 수치를 덧붙임
            lore.addAll(runes.effects(own));
            return SnowItem.of(gear.clone()).lore(lore.toArray(String[]::new));
        }, click -> {
            if (view.gear >= 0) runes.sound(click.player(), "remove");
            view.gear = -1;
            click.refresh();
        });
        gui.dynamic(s.getInt("rune-slot", 15), viewer -> {
            Rune rune = rune(viewer, view);
            return rune == null ? icon(viewer, "rune-empty", Var.all(), Map.of()) : SnowItem.of(runes.create(rune, 1));
        }, click -> {
            if (view.rune != null) runes.sound(click.player(), "remove");
            view.rune = null;
            click.refresh();
        });
        gui.dynamic(s.getInt("button.slot", 31), viewer -> {
            if (!ready(viewer, view)) return icon(viewer, "button.empty", Var.all(), Map.of());
            ItemStack gear = gear(viewer, view);
            Rune old = runes.engravedRune(gear);
            return icon(viewer, "button.ready", Var.all(Var.mini("gear", TextUtil.effectiveName(gear)), Var.mini("rune", runes.nameOf(view.rune))),
                    Map.of("replace", old == null ? List.of() : List.of(Mini.mm(s.getString("replace-warning", ""), Var.mini("old", runes.nameOf(old))))));
        }, click -> engrave(click.player(), click.session(), view));
        if (s.getBoolean("info.enabled", true)) gui.set(s.getInt("info.slot", 8), icon(player, "info", Var.all(), Map.of()));
        if (s.getBoolean("back.enabled", true)) gui.set(s.getInt("back.slot", 0), icon(player, "back", Var.all(), Map.of()), click -> Scheduler.runEntity(darkforest.plugin(), click.player(), () -> back.accept(click.player())));
        if (altar != null && altar.enabled() && s.getBoolean("upgrade.enabled", true)) gui.set(s.getInt("upgrade.slot", 1), icon(player, "upgrade", Var.all(), Map.of()), click -> Scheduler.runEntity(darkforest.plugin(), click.player(), () -> altar.open(click.player(), again -> open(again, back))));
        gui.open(player);
        runes.sound(player, "open");
    }

    private void refuse(Player player, String message, Var... vars) {
        runes.notice().send(player, message, vars);
        runes.sound(player, "invalid");
    }

    /** @return 새길 수 없는 이유(메시지 키). 새길 수 있으면 null */
    private String refusal(ItemStack gear, Rune rune) {
        if (runes.engravedRune(gear) != null && !runes.config().getBoolean("engrave.allow-replace", true)) return "engrave-already";
        return rune == null || runes.fits(rune, gear) ? null : "engrave-wrong-gear";
    }

    private void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof GuiSession session) || !ID.equals(session.gui().id())) return;
        if (event.getRawSlot() < event.getView().getTopInventory().getSize() || !(event.getWhoClicked() instanceof Player player)) return;
        ItemStack clicked = event.getCurrentItem();
        if (!(session.data().get(VIEW) instanceof View view) || clicked == null || clicked.getType().isAir()) return;
        Rune picked = runes.runeOf(clicked);
        if (picked != null) {
            ItemStack gear = gear(player, view);
            String why = gear == null ? null : refusal(gear, picked);
            if (why != null) {
                refuse(player, why, Var.text("groups", runes.groupNames(picked)));
                return;
            }
            view.rune = picked;
        } else {
            if (!runes.gear(clicked)) {
                refuse(player, "engrave-not-gear");
                return;
            }
            Rune rune = rune(player, view);
            String why = refusal(clicked, rune);
            if (why != null) {
                refuse(player, why, Var.text("groups", rune == null ? "" : runes.groupNames(rune)));
                return;
            }
            view.gear = event.getSlot();
            view.snapshot = clicked.clone();
        }
        runes.sound(player, "select");
        session.refresh();
    }

    private void engrave(Player player, GuiSession session, View view) {
        ItemStack gear = gear(player, view);
        Rune rune = rune(player, view);
        if (!enabled() || gear == null || rune == null) {
            refuse(player, "engrave-not-ready");
            session.refresh();
            return;
        }
        String why = refusal(gear, rune);
        if (why != null) {
            refuse(player, why, Var.text("groups", runes.groupNames(rune)));
            return;
        }
        Rune before = runes.engravedRune(gear);
        RuneEngraveEvent pre = new RuneEngraveEvent(player, gear, rune.view(), before == null ? null : before.view());
        Bukkit.getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            if (pre.getCancelMessage() != null) TextUtil.send(player, pre.getCancelMessage());
            runes.sound(player, "invalid");
            return;
        }
        gear = gear(player, view); // 이벤트를 받은 플러그인이 인벤토리를 바꿨을 수 있음
        if (gear == null || rune(player, view) == null) {
            refuse(player, "engrave-not-ready");
            session.refresh();
            return;
        }
        runes.takeOne(player, rune.id());
        String name = TextUtil.effectiveName(gear);
        ItemStack done = gear.clone();
        runes.engrave(done, rune);
        player.getInventory().setItem(view.gear, done);
        view.snapshot = done.clone();
        view.rune = null;
        runes.notice().send(player, "engraved", Var.mini("gear", name), Var.mini("rune", runes.nameOf(rune)));
        runes.sound(player, "engrave");
        runes.celebrate(player, rune.grade());
        Bukkit.getPluginManager().callEvent(new RuneEngravedEvent(player, done, rune.view(), before == null ? null : before.view()));
        session.refresh();
    }
}
