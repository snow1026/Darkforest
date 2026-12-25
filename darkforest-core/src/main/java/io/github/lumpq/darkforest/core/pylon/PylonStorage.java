package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Patterns;
import io.github.lumpq.darkforest.core.common.gui.ConfigItem;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.JsonFile;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 파일런마다 하나씩 있는 공용 창고입니다. 가문 구성원이 동시에 열어도 아이템이 복사되지 않도록 페이지마다 실제 인벤토리
 * 하나를 함께 사용합니다. 내용은 pylon/storage/&lt;파일런 ID&gt;.json에 저장합니다.
 */
public final class PylonStorage {
    /** 창고 한 페이지. nav는 페이지 이동 줄이 시작하는 칸이며 없으면 크기와 같음 */
    static final class Page implements InventoryHolder {
        final String pylon;
        final int index;
        int nav;
        Inventory inventory;
        volatile boolean closed;
        /** 읽지 못한 아이템의 저장된 내용. 첫 페이지에만 담으며, 저장할 때 그대로 다시 적음 */
        final List<String> unreadable = new ArrayList<>();

        Page(String pylon, int index) {
            this.pylon = pylon;
            this.index = index;
        }

        @Override public @NonNull Inventory getInventory() { return inventory; }
    }

    private static final class Data {
        Map<Integer, String> items = new HashMap<>();
        /** 이 서버에서 읽지 못한 아이템. 읽을 수 있는 서버로 돌아가면 빈칸에 다시 넣음 */
        List<String> unreadable = new ArrayList<>();
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final Map<String, List<Page>> open = new ConcurrentHashMap<>();
    private final Set<String> saving = ConcurrentHashMap.newKeySet();

    PylonStorage(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
    }

    private ConfigurationSection gui() { return plugin.getConfig().getConfigurationSection("pylon-menu.storage"); }

    private JsonFile<Data> file(String id) {
        return new JsonFile<>(plugin.getDataFolder().toPath().resolve("pylon/storage/" + id + ".json"), Data.class, Data::new, plugin.getLogger());
    }

    /** 강화로 늘어난 줄이나 페이지 */
    private int bonus(PylonData pylon, String key) { return pylon == null ? 0 : (int) darkforest.pylonService().upgrades().number(pylon, key); }

    /** 설정의 줄 수나 페이지 수가 줄어 들어갈 자리가 없는 아이템은 overflow에 담음 */
    private synchronized List<Page> pages(String id, List<ItemStack> overflow) {
        List<Page> cached = open.get(id);
        if (cached != null) return cached;
        PylonData pylon = darkforest.pylonService().byId(id);
        int pages = Math.clamp(plugin.getConfig().getInt("pylon.storage.pages", 1) + bonus(pylon, "storage-pages"), 1, 100);
        int rows = Math.clamp(plugin.getConfig().getInt("pylon.storage.rows", 3) + bonus(pylon, "storage-rows"), 1, pages > 1 ? 5 : 6);
        List<Page> created = new ArrayList<>();
        for (int i = 0; i < pages; i++) {
            Page page = new Page(id, i);
            page.nav = rows * 9;
            String title = Mini.mm(gui().getString("title", "파일런 창고"), Var.text("page", i + 1), Var.text("pages", pages));
            page.inventory = darkforest.platform().inventory(page, page.nav + (pages > 1 ? 9 : 0), title);
            if (pages > 1) navigation(page, pages);
            created.add(page);
        }
        Data data = file(id).load();
        List<String> unreadable = created.getFirst().unreadable;
        if (data.items != null) data.items.forEach((slot, encoded) -> {
            ItemStack item = read(encoded);
            int page = slot / (rows * 9);
            if (item == null) unreadable.add(encoded);
            else if (page < pages) created.get(page).inventory.setItem(slot % (rows * 9), item);
            else overflow.add(item);
        });
        if (data.unreadable != null) for (String encoded : data.unreadable) {
            ItemStack item = read(encoded);
            if (item == null) unreadable.add(encoded);
            else if (!putFirstEmpty(created, item)) overflow.add(item);
        }
        if (!unreadable.isEmpty()) plugin.getLogger().warning("파일런 창고 " + id + " 에 읽지 못한 아이템이 " + unreadable.size() + "개 있습니다. 지우지 않고 보관하며, 읽을 수 있게 되면 창고에 다시 나타납니다.");
        open.put(id, created);
        return created;
    }

    /** @return 읽지 못했으면 null */
    private ItemStack read(String encoded) {
        try {
            ItemStack item = darkforest.platform().deserialize(Base64.getDecoder().decode(encoded));
            return ItemUtil.isEmpty(item) ? null : item;
        } catch (Exception | LinkageError e) {
            plugin.getLogger().fine("파일런 창고 아이템을 읽지 못했습니다: " + e);
            return null;
        }
    }

    private static boolean putFirstEmpty(List<Page> pages, ItemStack item) {
        for (Page page : pages) {
            for (int slot = 0; slot < page.nav; slot++) {
                if (!ItemUtil.isEmpty(page.inventory.getItem(slot))) continue;
                page.inventory.setItem(slot, item);
                return true;
            }
        }
        return false;
    }

    private void navigation(Page page, int pages) {
        ItemStack filler = button("filler", page, pages);
        // 배경이 비치도록 모양 없는 아이템으로 채움. 칸이 비면 Shift 클릭한 아이템이 들어오므로 비워 둘 수는 없음
        if (darkforest.textures().enabled() && gui().getBoolean("design.enable", true)) ItemUtil.editMeta(filler, meta -> meta.setItemModel(NamespacedKey.minecraft("air")));
        for (int slot = page.nav; slot < page.nav + 9; slot++) page.inventory.setItem(slot, filler);
        if (page.index > 0) page.inventory.setItem(page.nav + 3, button("previous", page, pages));
        if (page.index < pages - 1) page.inventory.setItem(page.nav + 5, button("next", page, pages));
    }

    private ItemStack button(String name, Page page, int pages) {
        ConfigItem item = ConfigItem.parse(gui().getConfigurationSection(name), Material.GRAY_STAINED_GLASS_PANE, plugin.getLogger(), name.equals("filler"), "pylon.yml");
        if (item == null) return new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        // 모든 사람이 같은 아이템을 보므로 팩이 없는 사람에게 깨져 보이지 않도록 바닐라 모양만 사용
        return item.build(Var.all(Var.text("page", page.index + 1), Var.text("pages", pages)), Map.of(), Set.of(), false).build();
    }

    void open(Player player, PylonData pylon, int index) {
        List<ItemStack> overflow = new ArrayList<>();
        List<Page> pages = pages(pylon.id, overflow);
        if (!overflow.isEmpty()) save(pylon.id);
        overflow.forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
        Page page = pages.get(Math.clamp(index, 0, pages.size() - 1));
        if (page.closed) return;
        player.openInventory(page.inventory);
        if (!gui().getBoolean("design.enable", true)) return;
        // 창은 모두가 함께 쓰므로 배경은 팩을 적용한 사람의 제목에만 넣음
        String text = gui().getBoolean("design.show-title", true) ? Mini.mm(gui().getString("title", ""), Var.text("page", page.index + 1), Var.text("pages", pages.size())) : "";
        String title = darkforest.textures().title(player, gui().getString("design.name", "gui/pylon_storage") + (pages.size() > 1 ? "_nav" : ""), page.nav / 9, List.of(), "", text);
        if (title == null) return;
        try {
            player.getOpenInventory().setTitle(SnowText.of(title).legacy());
        } catch (RuntimeException e) {
            plugin.getLogger().fine("창고 배경을 적용하지 못했습니다: " + e.getMessage());
        }
    }

    /** 다음 틱에 저장. 여러 번 눌러도 한 번만 저장함 */
    void changed(Page page, Player player) {
        if (!saving.add(page.pylon)) return;
        Scheduler.runEntity(plugin, player, () -> save(page.pylon), () -> save(page.pylon));
    }

    void save(String id) {
        saving.remove(id);
        List<Page> pages = open.get(id);
        if (pages == null || pages.getFirst().closed) return;
        Data data = new Data();
        data.unreadable.addAll(pages.getFirst().unreadable);
        for (Page page : pages) {
            for (int slot = 0; slot < page.nav; slot++) {
                ItemStack item = page.inventory.getItem(slot);
                if (!ItemUtil.isEmpty(item)) data.items.put(page.index * page.nav + slot, Base64.getEncoder().encodeToString(darkforest.platform().serialize(item)));
            }
        }
        file(id).save(data);
    }

    /** 파일런이 사라짐. 열려 있는 창을 닫고 내용을 모두 꺼냄 */
    synchronized List<ItemStack> take(PylonData pylon) {
        List<ItemStack> items = new ArrayList<>();
        List<Page> pages = pages(pylon.id, items);
        for (Page page : pages) {
            page.closed = true;
            for (int slot = 0; slot < page.nav; slot++) {
                ItemStack item = page.inventory.getItem(slot);
                if (!ItemUtil.isEmpty(item)) items.add(item.clone());
            }
            page.inventory.clear();
            for (HumanEntity viewer : new ArrayList<>(page.inventory.getViewers())) Scheduler.runEntity(plugin, viewer, viewer::closeInventory);
        }
        open.remove(pylon.id);
        List<String> unreadable = pages.getFirst().unreadable;
        if (!unreadable.isEmpty()) { // 꺼내 줄 수 없으므로 관리자가 되살릴 수 있게 따로 남김
            Data left = new Data();
            left.unreadable.addAll(unreadable);
            String name = pylon.id + "-" + System.currentTimeMillis();
            if (!new JsonFile<>(plugin.getDataFolder().toPath().resolve("pylon/unreadable/" + name + ".json"), Data.class, Data::new, plugin.getLogger()).save(left)) return items;
            plugin.getLogger().warning("사라진 파일런 창고에 읽지 못한 아이템이 " + unreadable.size() + "개 있어 pylon/unreadable/" + name + ".json 에 남겼습니다.");
        }
        file(pylon.id).delete();
        return items;
    }

    static void scatter(Location location, List<ItemStack> items) {
        if (location == null) return;
        Location center = location.clone().add(0.5, 0.5, 0.5);
        for (ItemStack item : items) location.getWorld().dropItemNaturally(center, item);
    }

    /** 줄 수, 페이지 수, 제목을 다시 적용. 열려 있는 창은 닫고 다음에 열 때 새로 만듦 */
    synchronized void reload() {
        for (String id : new ArrayList<>(open.keySet())) {
            save(id);
            List<Page> pages = open.remove(id);
            if (pages == null) continue;
            for (Page page : pages) {
                page.closed = true;
                for (HumanEntity viewer : new ArrayList<>(page.inventory.getViewers())) Scheduler.runEntity(plugin, viewer, viewer::closeInventory);
            }
        }
    }

    /** 관리자가 엶. 가문 구성원과 같은 인벤토리를 씀 */
    public void openFor(Player admin, PylonData pylon) { open(admin, pylon, 0); }

    public boolean viewing(Player player) { return player.getOpenInventory().getTopInventory().getHolder() instanceof Page; }

    /** 저장된 내용을 백업의 내용으로 바꿈. 열려 있는 창은 닫음 */
    synchronized void replace(String id, byte[] json) {
        List<Page> pages = open.remove(id);
        if (pages != null) for (Page page : pages) {
            page.closed = true;
            for (HumanEntity viewer : new ArrayList<>(page.inventory.getViewers())) Scheduler.runEntity(plugin, viewer, viewer::closeInventory);
        }
        saving.remove(id);
        Data data = json == null ? new Data() : new com.google.gson.Gson().fromJson(new String(json, java.nio.charset.StandardCharsets.UTF_8), Data.class);
        if (data == null) data = new Data();
        if (data.items == null) data.items = new HashMap<>();
        if (data.unreadable == null) data.unreadable = new ArrayList<>();
        if (!file(id).save(data)) throw new IllegalStateException("창고 파일을 저장하지 못했습니다.");
    }

    /** 창고에 넣을 수 없는 아이템인지. pylon.storage.blocked-items 는 재질(* 사용 가능)이나 items.yml 의 ID */
    boolean blocked(ItemStack item) {
        if (ItemUtil.isEmpty(item)) return false;
        List<String> rules = plugin.getConfig().getStringList("pylon.storage.blocked-items");
        if (rules.isEmpty()) return false;
        String id = darkforest.items().idOf(item);
        return rules.stream().anyMatch(rule -> rule.equalsIgnoreCase(id)
                || Patterns.glob(rule).matcher(item.getType().name()).matches());
    }

    /** 창고에 든 아이템의 사본. 열려 있으면 지금 내용, 아니면 저장된 내용 */
    synchronized List<ItemStack> contents(String id) {
        List<ItemStack> items = new ArrayList<>();
        List<ItemStack> overflow = new ArrayList<>();
        boolean loaded = open.containsKey(id);
        for (Page page : pages(id, overflow)) {
            for (int slot = 0; slot < page.nav; slot++) {
                ItemStack item = page.inventory.getItem(slot);
                if (!ItemUtil.isEmpty(item)) items.add(item.clone());
            }
        }
        if (!loaded) open.remove(id); // 보기만 했으므로 넘친 아이템이 사라지지 않도록 불러온 내용을 남기지 않음
        items.addAll(overflow);
        return items;
    }

    void shutdown() {
        for (String id : new ArrayList<>(open.keySet())) save(id);
    }
}
