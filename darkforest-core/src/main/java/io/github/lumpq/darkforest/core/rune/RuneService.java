package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Feedback;
import io.github.lumpq.darkforest.core.common.Notice;
import io.github.lumpq.darkforest.core.rune.RuneBook.Grade;
import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.texture.Textures;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.ItemTexture;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** 룬 아이템을 만들고 구별하며, 장비에 새깁니다. 설정은 runes.yml */
public final class RuneService implements Listener {
    private final DarkforestImpl darkforest;
    private final NamespacedKey key;
    private final NamespacedKey engravedKey;
    private final NamespacedKey engravedLoreKey;
    private final Notice notice;
    private volatile RuneBook book;

    public RuneService(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.key = new NamespacedKey(darkforest.plugin(), "rune");
        this.engravedKey = new NamespacedKey(darkforest.plugin(), "rune_engraved");
        this.engravedLoreKey = new NamespacedKey(darkforest.plugin(), "rune_engraved_lore");
        this.notice = new Notice(darkforest.plugin(), "runes.messages");
        reload();
    }

    public void reload() {
        darkforest.runes().extend(config()); // 애드온이 더한 속성
        book = new RuneBook(config());
    }

    ConfigurationSection config() { return darkforest.plugin().getConfig().getConfigurationSection("runes"); }
    RuneBook book() { return book; }
    Notice notice() { return notice; }
    public boolean enabled() { return config().getBoolean("enabled", true); }

    void sound(Player player, String name) {
        Feedback.play(player, Feedback.parseSound(config().getConfigurationSection("sounds." + name), darkforest.plugin().getLogger(), "runes.yml", name));
    }

    // ------------------------------------------------------------ 아이템
    private String read(ItemStack item, NamespacedKey from) {
        return ItemUtil.isEmpty(item) || !item.hasItemMeta() ? null : item.getItemMeta().getPersistentDataContainer().get(from, PersistentDataType.STRING);
    }

    /** @return 저장된 룬 ID(속성:등급). 룬이 아니면 null */
    public String idOf(ItemStack item) { return read(item, key); }

    /** @return 룬 아이템의 룬. 룬이 아니거나 설정에서 사라졌으면 null */
    Rune runeOf(ItemStack item) { return book.rune(idOf(item)); }

    /** @return 룬 아이템의 등급. 룬이 아니면 null */
    public String gradeOf(ItemStack item) {
        Rune rune = runeOf(item);
        return rune == null ? null : rune.grade().key();
    }

    /** @return 룬 아이템을 새길 수 있는 장비의 종류: weapon, bow, armor */
    public List<String> kindsOf(ItemStack item) {
        Rune rune = runeOf(item);
        return rune == null ? List.of() : rune.element().kinds();
    }

    /** @param id 속성:등급. 없는 룬이면 null */
    public ItemStack create(String id, int amount) {
        Rune rune = book.rune(id);
        return rune == null ? null : create(rune, amount);
    }

    ItemStack create(Rune rune, int amount) {
        ConfigurationSection s = config().getConfigurationSection("item");
        Material material = Material.matchMaterial(config().getString("elements." + rune.element().id() + ".material", ""));
        Var vars = Var.all(Var.mini("grade", gradeName(rune.grade())), Var.text("groups", groupNames(rune)), Var.text("kinds", kindNames(rune)));
        List<String> lore = new ArrayList<>();
        for (String line : s.getStringList("lore")) {
            if (line.trim().equals("<effects>")) lore.addAll(effects(rune));
            else lore.add(Mini.mm(line, vars));
        }
        SnowItem item = SnowItem.of(material == null || !material.isItem() || material.isAir() ? Material.AMETHYST_SHARD : material).amount(Math.clamp(amount, 1, 64)).name(nameOf(rune))
                .lore(lore.toArray(String[]::new)).data(key, PersistentDataType.STRING, rune.id());
        String texture = config().getString("elements." + rune.element().id() + ".texture", "item/rune_" + rune.element().id()) + "_" + rune.grade().key();
        // 그림이 없는 새 속성은 material 모양 그대로
        if (darkforest.textures().enabled() && (texture.contains(":") || darkforest.textures().itemNames().contains(texture.substring(texture.lastIndexOf('/') + 1)))) item.texture(ItemTexture.fromId(Textures.id(texture)));
        if (config().getBoolean("grades." + rune.grade().key() + ".glint", false)) item.glint(true);
        if (bordered("item")) item.tooltipStyle(Textures.tooltip(rune.grade().key()));
        return item.build();
    }

    /** 설명창의 테두리를 등급 색으로 바꿀지 */
    private boolean bordered(String where) { return darkforest.textures().enabled() && config().getBoolean("tooltip." + where, true); }

    /** 이 등급의 최종 능력치. 기술마다 제목 한 줄과 수치 줄 */
    List<String> effects(Rune rune) {
        ConfigurationSection s = config().getConfigurationSection("description");
        List<String> out = new ArrayList<>();
        for (RuneBook.Skill skill : rune.skills()) {
            out.add(Mini.mm(s.getString("skill-line", "").replace("<rune-color>", color(rune.grade())), Var.text("name", skill.name()), Var.text("when", skill.when())));
            for (String[] stat : skill.stats()) out.add(Mini.mm(s.getString("stat-line", ""), Var.text("label", stat[0]), Var.text("value", stat[1])));
        }
        return out;
    }

    /** 다음 등급에서 새로 생기거나 달라지는 능력치. 가장 높은 등급이면 빈 목록 */
    List<String> next(Rune rune) {
        Rune next = rune.next();
        if (next == null) return List.of();
        ConfigurationSection s = config().getConfigurationSection("description");
        List<String> now = new ArrayList<>(), out = new ArrayList<>();
        for (RuneBook.Skill skill : rune.skills()) for (String[] stat : skill.stats()) now.add(skill.name() + "|" + stat[0] + "|" + stat[1]);
        for (RuneBook.Skill skill : next.skills()) {
            List<String[]> changed = skill.stats().stream().filter(stat -> !now.contains(skill.name() + "|" + stat[0] + "|" + stat[1])).toList();
            if (changed.isEmpty()) continue;
            out.add(Mini.mm(s.getString("skill-line", "").replace("<rune-color>", color(next.grade())), Var.text("name", skill.name()), Var.text("when", skill.when())));
            for (String[] stat : changed) out.add(Mini.mm(s.getString("stat-line", ""), Var.text("label", stat[0]), Var.text("value", stat[1])));
        }
        return out;
    }

    private String color(Grade grade) { return config().getString("grades." + grade.key() + ".color", "<white>"); }
    String gradeName(Grade grade) { return color(grade) + config().getString("grades." + grade.key() + ".name", grade.key()); }

    /** 등급의 색을 입힌 이름 */
    String nameOf(Rune rune) { return color(rune.grade()) + Mini.mm(config().getString("item.name", "<element>"), Var.mini("element", rune.element().name())); }

    // ------------------------------------------------------------ 각인
    /** @return 장비에 새긴 룬 ID. 없으면 null */
    public String engraved(ItemStack item) { return read(item, engravedKey); }

    Rune engravedRune(ItemStack item) { return book.rune(engraved(item)); }

    /** 룬을 새길 수 있는 장비인지. items.yml 의 groups 에 있고, 그 장비에 새길 룬이 하나라도 있어야 함 */
    boolean gear(ItemStack item) {
        if (ItemUtil.isEmpty(item) || item.getAmount() != 1 || idOf(item) != null || darkforest.enhanceEngine().ruleOf(item) == null) return false;
        String group = darkforest.enhanceEngine().ruleOf(item).name();
        return book.elements().stream().anyMatch(element -> element.groups().contains(group));
    }

    boolean fits(Rune rune, ItemStack item) { return gear(item) && rune.element().groups().contains(darkforest.enhanceEngine().ruleOf(item).name()); }

    /** 그 종류(weapon, bow, armor)의 장비인지 */
    boolean kind(String kind, ItemStack item) {
        if (ItemUtil.isEmpty(item)) return false;
        var rule = darkforest.enhanceEngine().ruleOf(item);
        return rule != null && book.groups(kind).contains(rule.name());
    }

    /** 새길 수 있는 장비의 종류. 예) 무기 */
    String kindNames(Rune rune) { return rune.element().kinds().stream().map(kind -> config().getString("kinds." + kind + ".name", kind)).collect(Collectors.joining("·")); }

    /** 새길 수 있는 장비 그룹의 이름 */
    String groupNames(Rune rune) {
        return rune.element().groups().stream().map(group -> config().getString("engrave.group-names." + group, group)).collect(Collectors.joining(", "));
    }

    /** 장비의 설명 맨 아래에 적는 줄 */
    private List<String> engravedLines(Rune rune) {
        List<String> block = new ArrayList<>();
        for (String line : config().getStringList("engrave.lore")) {
            if (line.trim().equals("<effects>")) block.addAll(effects(rune));
            else block.add(Mini.mm(line.replace("<rune-color>", color(rune.grade())), Var.text("skills", rune.skills().stream().map(RuneBook.Skill::name).collect(Collectors.joining(", "))), Var.mini("rune", nameOf(rune)), Var.mini("grade", gradeName(rune.grade()))));
        }
        return block;
    }

    /** 장비에 룬을 새기고 설명을 고침. 이미 새긴 룬은 사라짐 */
    void engrave(ItemStack item, Rune rune) {
        List<String> lore = ItemUtil.lore(item.getItemMeta());
        String old = SnowItem.get(item, engravedLoreKey, PersistentDataType.STRING);
        if (old != null && !old.isEmpty()) ItemUtil.removeBlock(lore, old);
        List<String> block = engravedLines(rune);
        lore.addAll(block);
        ItemUtil.lore(item, lore, meta -> {
            if (bordered("gear")) meta.setTooltipStyle(NamespacedKey.fromString(Textures.tooltip(rune.grade().key())));
            var data = meta.getPersistentDataContainer();
            data.set(engravedKey, PersistentDataType.STRING, rune.id());
            data.set(engravedLoreKey, PersistentDataType.STRING, block.stream().map(Mini::plain).collect(Collectors.joining("\n")));
        });
    }

    /** 장비에 새긴 룬과 그 설명을 지움. @return 새긴 룬이 있었으면 true */
    boolean erase(ItemStack item) {
        if (engraved(item) == null) return false;
        List<String> lore = ItemUtil.lore(item.getItemMeta());
        String old = read(item, engravedLoreKey);
        if (old != null && !old.isEmpty()) ItemUtil.removeBlock(lore, old);
        ItemUtil.lore(item, lore, meta -> {
            if (meta.getTooltipStyle() != null && meta.getTooltipStyle().toString().startsWith(Textures.tooltip(""))) meta.setTooltipStyle(null);
            meta.getPersistentDataContainer().remove(engravedKey);
            meta.getPersistentDataContainer().remove(engravedLoreKey);
        });
        return true;
    }

    /** 강화나 인챈트로 설명이 다시 쓰인 뒤에도 룬 설명이 맨 아래에 오게 함 */
    public static void settle(ItemStack item) {
        RuneService runes = DarkforestImpl.get() == null ? null : DarkforestImpl.get().runeService();
        String own = runes == null ? null : runes.read(item, runes.engravedLoreKey);
        if (own == null || own.isEmpty()) return;
        List<String> lore = ItemUtil.lore(item.getItemMeta()), block = List.of(own.split("\n", -1));
        int at = Collections.indexOfSubList(lore.stream().map(Mini::plain).toList(), block);
        if (at < 0 || at + block.size() == lore.size()) return;
        List<String> moved = new ArrayList<>(lore.subList(at, at + block.size()));
        lore.subList(at, at + block.size()).clear();
        lore.addAll(moved);
        ItemUtil.lore(item, lore, meta -> { });
    }

    /** 설정이 바뀌기 전에 적힌 설명을 지금 수치에 맞게 고침 */
    void refresh(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            Rune own = runeOf(item), engraved = own == null ? engravedRune(item) : null;
            if (own != null) {
                ItemStack now = create(own, item.getAmount());
                if (!now.isSimilar(item)) player.getInventory().setItem(slot, now);
            } else if (engraved != null && !engravedLines(engraved).stream().map(Mini::plain).collect(Collectors.joining("\n")).equals(read(item, engravedLoreKey))) {
                ItemStack now = item.clone();
                engrave(now, engraved);
                player.getInventory().setItem(slot, now);
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { if (enabled()) refresh(event.getPlayer()); }

    // ------------------------------------------------------------ 인벤토리
    int count(Player player, String id) {
        int total = 0;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (ItemStack item : contents) if (id.equals(idOf(item))) total += item.getAmount();
        return total;
    }

    /** 인벤토리에서 룬 하나를 씀. 먼저 {@link #count} 로 확인할 것 */
    void takeOne(Player player, String id) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int slot = 0; slot < contents.length; slot++) if (id.equals(idOf(contents[slot]))) {
            ItemStack item = contents[slot];
            item.setAmount(item.getAmount() - 1);
            player.getInventory().setItem(slot, item.getAmount() <= 0 ? null : item);
            return;
        }
    }

    public void give(Player player, String id, int amount) {
        for (int left = amount; left > 0; left -= 64) {
            ItemStack item = create(id, Math.min(64, left));
            if (item != null) SnowItem.of(item).giveOrDrop(player);
        }
    }

    /** 그 등급으로 올랐을 때의 소리와 파티클. 파티클은 주변 사람에게도 보임 */
    void celebrate(Player player, Grade grade) {
        ConfigurationSection s = config().getConfigurationSection("grades." + grade.key());
        if (s == null) return;
        Feedback.play(player, Feedback.parseSound(s.getConfigurationSection("sound"), darkforest.plugin().getLogger(), "runes.yml", grade.key()));
        String name = s.getString("particle.type", "none").trim().toLowerCase(Locale.ROOT);
        int count = Math.clamp(s.getInt("particle.count", 0), 0, 2000);
        if (name.isEmpty() || name.equals("none") || count == 0) return;
        try {
            Particle particle = Registry.PARTICLE_TYPE.get(NamespacedKey.minecraft(name));
            if (particle != null && particle.getDataType() == Void.class) player.getWorld().spawnParticle(particle, player.getLocation().add(0, 1.2, 0), count, 0.7, 0.9, 0.7, 0.12);
        } catch (IllegalArgumentException ignored) { } // 이름 형식이 잘못됨
    }

    /** 룬이 바닐라 조합법의 재료로 사라지지 않게 함 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) if (idOf(item) != null) {
            event.getInventory().setResult(null);
            return;
        }
    }
}
