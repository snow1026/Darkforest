package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.core.common.Common;
import io.github.lumpq.darkforest.core.pack.Pack;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.cost.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.logging.Logger;

/** items.yml 의 custom: 섹션. 커스텀 아이템 정의, 비용으로 인정할 아이템 판별, 지급/차감/생성 */
@SuppressWarnings("unused")
public final class CustomItems implements CostItems {
    public static final CustomItems EMPTY = new CustomItems(Map.of(), null, null);

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final Map<String, Def> defs;
    private final Pack pack;
    private final NamespacedKey markerKey;

    private CustomItems(Map<String, Def> defs, Pack pack, NamespacedKey markerKey) {
        this.defs = defs;
        this.pack = pack;
        this.markerKey = markerKey;
    }

    @Override public Def get(String id) { return findById(defs, id); }

    static Def findById(Map<String, Def> defs, String id) {
        if (id == null) return null;
        Def exact = defs.get(id);
        if (exact != null) return exact;
        return defs.get(id.replace('_', '-'));
    }

    @Override public Collection<String> ids() { return Collections.unmodifiableSet(defs.keySet()); }

    public static CustomItems load(Logger log, ConfigurationSection s, Pack pack, Common common) {
        NamespacedKey markerKey = common.key("custom_item");
        if (s == null) return new CustomItems(Map.of(), pack, markerKey);
        Map<String, Def> map = new LinkedHashMap<>();
        for (String id : s.getKeys(false)) {
            ConfigurationSection e = s.getConfigurationSection(id);
            if (e == null) continue;
            try {
                map.put(id, parseDef(id, e, pack));
            } catch (RuntimeException ex) {
                log.warning("[costs.yml] items." + id + " 설정 오류: " + ex.getMessage());
            }
        }
        return new CustomItems(map, pack, markerKey);
    }

    public NamespacedKey markerKey() { return markerKey; }

    public Def parseInline(String id, ConfigurationSection s) {
        return parseDef(id, s, pack);
    }

    /** 정의 한 개 읽기. costs 항목에 material 등을 직접 적은 "인라인 정의"에도 사용 */
    public static Def parseDef(String id, ConfigurationSection s) {
        return parseDef(id, s, null);
    }

    private static Def parseDef(String id, ConfigurationSection s, Pack pack) {
        String matName = s.getString("material");
        Material m = matName == null ? null : Material.matchMaterial(matName);
        if (m == null || m.isAir() || !m.isItem()) throw new IllegalArgumentException("material 이 올바르지 않습니다: " + matName);

        List<Float> cmd = new ArrayList<>();
        Object raw = s.get("custom-model-data");
        if (raw instanceof Number n) cmd.add(n.floatValue());
        else if (raw instanceof List<?> list) for (Object o : list) if (o instanceof Number n) cmd.add(n.floatValue());

        NamespacedKey model = null;
        String modelName = s.getString("item-model");
        if (modelName != null && !modelName.isBlank()) {
            model = NamespacedKey.fromString(modelName.toLowerCase(Locale.ROOT));
            // pack: 리소스팩 에셋 참조. pack/<type>/<path>.png 또는 .json(3D 모델) -> item-model 을 자동으로 지정
            //   pack: { type: item, path: enhance/enhance_stone }   또는 간단히   pack: enhance/enhance_stone
            ConfigurationSection pk = s.getConfigurationSection("pack");
            String packPath = pk != null ? pk.getString("path") : (s.isString("pack") ? s.getString("pack") : null);
            if (model == null && packPath != null && !packPath.isBlank()) {
                model = pack == null ? null : pack.itemModel(pk != null ? pk.getString("type", "item") : "item", packPath);
            }
            if (model == null) throw new IllegalArgumentException("item-model 형식이 올바르지 않습니다: " + modelName);
        }

        EnumSet<MatchPart> match = EnumSet.noneOf(MatchPart.class);
        for (String p : s.getStringList("match")) {
            try {
                match.add(MatchPart.valueOf(p.trim().toUpperCase(Locale.ROOT).replace('-', '_')));
            } catch (IllegalArgumentException ignored) { }
        }
        if (match.isEmpty()) {
            match.add(MatchPart.MATERIAL);
            match.add(MatchPart.CUSTOM_MODEL_DATA);
            match.add(MatchPart.ITEM_MODEL);
        }

        Map<NamespacedKey, String> pdc = new LinkedHashMap<>();
        ConfigurationSection ps = s.getConfigurationSection("pdc");
        if (ps != null) {
            for (String k : ps.getKeys(false)) {
                NamespacedKey key = NamespacedKey.fromString(k.toLowerCase(Locale.ROOT));
                if (key != null) pdc.put(key, ps.getString(k, ""));
            }
        }
        return new Def(id, m, s.getString("name"), s.getStringList("lore"), cmd,
                s.getStringList("custom-model-data-strings"), model, s.getBoolean("glow", false), match, pdc);
    }

    // ------------------------------------------------------------ 판별
    public boolean matches(Def def, ItemStack stack) {
        return matches(def, stack, markerKey);
    }

    private static boolean matches(Def def, ItemStack stack, NamespacedKey markerKey) {
        if (stack == null || stack.getType().isAir()) return false;
        ItemMeta meta = stack.getItemMeta();
        for (MatchPart part : def.match()) {
            switch (part) {
                case MATERIAL -> {
                    if (stack.getType() != def.material()) return false;
                }
                case CUSTOM_MODEL_DATA -> {
                    if (!def.modelData().isEmpty() || !def.modelStrings().isEmpty()) {
                        if (meta == null || !(ItemUtil.matchesCustomModelData(meta, def.modelData(), def.modelStrings()))) return false;
                    }
                }
                case ITEM_MODEL -> {
                    if (def.itemModel() != null) {
                        if (meta == null || !def.itemModel().equals(ItemUtil.itemModel(meta))) return false;
                    }
                }
                case MARKER -> {
                    if (meta == null || markerKey == null) return false;
                    String v = meta.getPersistentDataContainer().get(markerKey, PersistentDataType.STRING);
                    if (!def.id().equals(v)) return false;
                }
                case NAME -> {
                    if (def.name() == null) break;
                    if (meta == null || !meta.hasDisplayName()) return false;
                    String want = PLAIN.serialize(Common.mm(def.name()));
                    Component name = TextUtil.displayName(meta);
                    if (name != null && !want.equals(PLAIN.serialize(name))) return false;
                }
                case PDC -> {
                    if (meta == null) return false;
                    PersistentDataContainer pdc = meta.getPersistentDataContainer();
                    for (Map.Entry<NamespacedKey, String> en : def.pdc().entrySet()) {
                        if (!en.getValue().equals(pdc.get(en.getKey(), PersistentDataType.STRING))) return false;
                    }
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------ 인벤토리 조작
    /** 인벤토리(보조 손/장착 장비 제외)에서 정의와 일치하는 아이템 개수. excludeSlot 은 제외 */
    public int count(Player p, Def def, int excludeSlot) {
        int n = 0;
        ItemStack[] st = p.getInventory().getStorageContents();
        for (int i = 0; i < st.length; i++) {
            if (i == excludeSlot) continue;
            if (matches(def, st[i], markerKey)) n += st[i].getAmount();
        }
        return n;
    }

    /** amount 개를 차감. 개수가 모자라면 false (호출 전에 count 로 확인할 것) */
    public boolean take(Player p, Def def, int amount, int excludeSlot) {
        PlayerInventory inv = p.getInventory();
        int left = amount;
        for (int i = 0; i < 36 && left > 0; i++) {
            if (i == excludeSlot) continue;
            ItemStack s = inv.getItem(i);
            if (!matches(def, s, markerKey)) continue;
            int t = Math.min(left, s.getAmount());
            if (t >= s.getAmount()) {
                inv.setItem(i, null);
            } else {
                s.setAmount(s.getAmount() - t);
                inv.setItem(i, s);
            }
            left -= t;
        }
        return left == 0;
    }

    /** amount 개를 지급 (인벤토리가 가득 차면 바닥에 드롭) */
    public void give(Player p, Def def, int amount) {
        int n = amount;
        while (n > 0) {
            int give = Math.min(n, def.material().getMaxStackSize());
            Map<Integer, ItemStack> rest = p.getInventory().addItem(create(def, give));
            Location loc = p.getLocation();
            for (ItemStack r : rest.values()) loc.getWorld().dropItemNaturally(loc, r);
            n -= give;
        }
    }

    // ------------------------------------------------------------ 생성
    public ItemStack create(Def def, int amount) {
        Component displayName = def.name() == null ? null : Common.mm(def.name());
        List<Component> displayLore = def.lore().stream().map(Common::mm).toList();
        ItemStack it = new ItemStack(def.material());
        it.setAmount(Math.max(1, amount));
        ItemUtil.editMeta(it, meta -> {
            if (displayName != null) TextUtil.displayName(meta, displayName);
            if (!displayLore.isEmpty()) TextUtil.lore(meta, displayLore);
            if (!def.modelData().isEmpty() || !def.modelStrings().isEmpty()) {
                ItemUtil.setCustomModelData(meta, def.modelData(), def.modelStrings());
            }
            if (def.itemModel() != null) ItemUtil.setItemModel(meta, def.itemModel());
            if (def.glow()) ItemUtil.setGlintOverride(meta, true);
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            if (markerKey != null) pdc.set(markerKey, PersistentDataType.STRING, def.id());
            for (Map.Entry<NamespacedKey, String> en : def.pdc().entrySet()) {
                pdc.set(en.getKey(), PersistentDataType.STRING, en.getValue());
            }
        });
        return it;
    }
}
