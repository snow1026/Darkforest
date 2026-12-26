package io.github.lumpq.darkforest.core.materials;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.material.MaterialSource;
import io.github.lumpq.darkforest.core.common.Feedback;
import io.github.lumpq.darkforest.core.common.gui.MenuWindow;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.snowlib.event.SnowEvents;
import io.github.lumpq.snowlib.gui.GuiSession;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;

/** 숫돌을 대신하는 장비 분해 창입니다. 강화 창처럼 원본은 누르기 전까지 플레이어 인벤토리에 그대로 둡니다. */
public final class DismantleGui {
    private static final String ID = "darkforest-dismantle";
    private static final String VIEW = "view";
    private static final String PATH = MaterialService.ROOT + ".dismantle";

    private static final class View {
        int slot = -1;
        ItemStack snapshot;
    }

    private final DarkforestImpl darkforest;
    private final MaterialService materials;
    private final MenuWindow window;

    public DismantleGui(DarkforestImpl darkforest, MaterialService materials) {
        this.darkforest = darkforest;
        this.materials = materials;
        this.window = new MenuWindow(darkforest, "items.yml");
    }

    public void register() {
        SnowEvents.on(darkforest.plugin(), InventoryOpenEvent.class).ignoreCancelled().handle(this::onGrindstone);
        SnowEvents.on(darkforest.plugin(), InventoryClickEvent.class, this::onInventoryClick);
    }

    private ConfigurationSection config() { return darkforest.plugin().getConfig().getConfigurationSection(PATH); }

    // ------------------------------------------------------------ 숫돌
    private void onGrindstone(InventoryOpenEvent event) {
        if (event.getInventory().getType() != InventoryType.GRINDSTONE || !(event.getPlayer() instanceof Player player)) return;
        String mode = config().getString("grindstone", "menu").toLowerCase(Locale.ROOT);
        if (mode.equals("vanilla")) return;
        event.setCancelled(true);
        if (mode.equals("menu") && config().getBoolean("enabled", true)) Scheduler.runEntity(darkforest.plugin(), player, () -> open(player));
        else materials.notice().send(player, "grindstone-blocked");
    }

    // ------------------------------------------------------------ 결과 계산
    /** @return 분해하면 나오는 개수. 분해할 수 없으면 0 */
    static int pieces(ConfigurationSection config, ItemStack item) {
        int amount = Math.max(0, config.getInt("items." + item.getType().name(), 0));
        if (amount == 0 || !config.getBoolean("scale-by-durability", false) || item.getType().getMaxDurability() <= 0
                || !(item.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable meta)) return amount;
        double left = 1 - meta.getDamage() / (double) item.getType().getMaxDurability();
        return (int) Math.floor(amount * left + 1e-9);
    }

    /** 분해하면 나오는 재료. id 는 items.yml 의 custom */
    record Yield(String id, int amount) {}

    /** @return 룬을 분해하면 나오는 재료. 종류(weapon, bow, armor)에 따로 정한 것이 있으면 그것을 씀. 나오지 않으면 null */
    static Yield rune(ConfigurationSection config, String grade, List<String> kinds) {
        ConfigurationSection s = config.getConfigurationSection("runes");
        if (s == null || !s.getBoolean("enabled", true) || grade == null) return null;
        String path = kinds.stream().map(kind -> kind + "." + grade).filter(s::isConfigurationSection).findFirst().orElse(grade);
        int amount = s.getInt(path + ".amount", 0);
        return amount <= 0 ? null : new Yield(s.getString(path + ".item", "magic-shard"), amount);
    }

    private Yield outcome(ItemStack item) {
        if (darkforest.runeService() != null && darkforest.runeService().idOf(item) != null) return rune(config(), darkforest.runeService().gradeOf(item), darkforest.runeService().kindsOf(item));
        int amount = darkforest.items().idOf(item) != null ? 0 : pieces(config(), item);
        return amount <= 0 ? null : new Yield(config().getString("result", "enhance-stone"), amount);
    }

    /** @return 분해할 수 없는 이유(메시지 키). 분해할 수 있으면 null */
    private String refusal(ItemStack item) {
        if (outcome(item) == null) return "not-dismantlable";
        if (darkforest.runeService() != null && darkforest.runeService().idOf(item) != null) return null;
        if (!config().getBoolean("allow-engraved", false) && darkforest.runeService() != null && darkforest.runeService().engraved(item) != null) return "engraved";
        if (!config().getBoolean("allow-enhanced", false) && darkforest.enhanceEngine().getLevel(item) > 0) return "enhanced";
        if (!config().getBoolean("allow-enchanted", true) && !item.getEnchantments().isEmpty()) return "enchanted";
        return null;
    }

    /** @return 분해하면 나오는 재료. 분해할 수 없으면 null */
    Yield preview(ItemStack item) { return ItemUtil.isEmpty(item) || refusal(item) != null ? null : outcome(item); }

    private ItemStack source(Player player, View view) {
        if (view.slot < 0) return null;
        ItemStack real = player.getInventory().getItem(view.slot);
        return real != null && real.isSimilar(view.snapshot) && refusal(real) == null ? real : null;
    }

    // ------------------------------------------------------------ 창
    void open(Player player) {
        ConfigurationSection s = config().getConfigurationSection("menu");
        View view = new View();
        SnowGui gui = window.open(player, s, Var.all(), List.of(), "").id(ID).onOpen(session -> session.data().put(VIEW, view));
        gui.dynamic(s.getInt("target-slot", 11), viewer -> {
            ItemStack real = source(viewer, view);
            return real == null ? icon(viewer, "target-empty", Var.all()) : SnowItem.of(real.clone()).amount(1);
        }, null);
        gui.dynamic(s.getInt("result-slot", 15), viewer -> {
            ItemStack real = source(viewer, view);
            if (real == null) return icon(viewer, "result-empty", Var.all());
            Yield out = outcome(real);
            ItemStack result = darkforest.items().create(out.id(), Math.clamp(out.amount(), 1, 64));
            return result == null ? icon(viewer, "result-empty", Var.all()) : SnowItem.of(result);
        }, null);
        if (s.getBoolean("info.enabled", true)) gui.set(s.getInt("info.slot", 8), icon(player, "info", Var.all()));
        gui.dynamic(s.getInt("button.slot", 31), viewer -> {
            ItemStack real = source(viewer, view);
            return icon(viewer, real == null ? "button.empty" : "button.ready", real == null ? Var.all() : vars(real, outcome(real).amount()));
        }, click -> dismantle(click.player(), view, click.session()));
        gui.open(player);
    }

    private SnowItem icon(Player player, String path, Var vars) { return window.icon(player, config().getConfigurationSection("menu." + path), vars); }

    private Var vars(ItemStack item, int amount) {
        Yield out = outcome(item);
        ItemStack result = darkforest.items().create(out.id(), 1);
        return Var.all(Var.mini("item", TextUtil.effectiveName(item)), Var.mini("result", result == null ? "-" : TextUtil.effectiveName(result)), Var.text("amount", amount));
    }

    /** 내 인벤토리 클릭: 분해할 장비 선택. 이동은 SnowGui가 막음 */
    private void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof GuiSession session) || !ID.equals(session.gui().id())) return;
        if (event.getRawSlot() < event.getView().getTopInventory().getSize() || !(event.getWhoClicked() instanceof Player player)) return;
        if (!(session.data().get(VIEW) instanceof View view)) return;
        ItemStack clicked = event.getCurrentItem();
        if (ItemUtil.isEmpty(clicked)) return;
        String refusal = refusal(clicked);
        if (refusal != null) {
            materials.notice().send(player, refusal, Var.mini("item", TextUtil.effectiveName(clicked)));
            sound(player, "invalid");
            return;
        }
        view.slot = event.getSlot();
        view.snapshot = clicked.clone();
        session.refresh();
        sound(player, "select");
    }

    private void dismantle(Player player, View view, GuiSession session) {
        ItemStack real = source(player, view);
        if (real == null) { // 고르지 않았거나 그사이 바뀜
            view.slot = -1;
            sound(player, "invalid");
            session.refresh();
            return;
        }
        Yield out = outcome(real);
        String result = out.id();
        if (darkforest.items().create(result, 1) == null) {
            darkforest.plugin().getLogger().warning("[items.yml] materials.dismantle: 알 수 없는 아이템 " + result);
            return;
        }
        int amount = MaterialService.gain(player, MaterialSource.DISMANTLING, result, out.amount());
        if (amount < 1) { // 다른 플러그인이 막음
            sound(player, "invalid");
            return;
        }
        Var vars = vars(real, amount);
        ItemStack left = real.clone();
        left.setAmount(real.getAmount() - 1);
        player.getInventory().setItem(view.slot, left.getAmount() > 0 ? left : null);
        view.slot = -1;
        darkforest.items().giveDirect(player, result, amount);
        materials.notice().send(player, "dismantled", vars);
        sound(player, "success");
        session.refresh();
    }

    private void sound(Player player, String key) {
        Feedback.play(player, Feedback.parseSound(config().getConfigurationSection("sounds." + key), darkforest.plugin().getLogger(), "items.yml", key));
    }
}
