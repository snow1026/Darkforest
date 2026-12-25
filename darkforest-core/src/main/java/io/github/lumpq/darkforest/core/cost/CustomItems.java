package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Common;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.texture.Textures;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.cost.CostItems;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.ItemTexture;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemRarity;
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
    public static final CustomItems EMPTY = new CustomItems(Map.of(), Map.of(), null, false);


    private final Map<String, Def> defs;
    private final Map<String, Extra> extras;
    private final NamespacedKey markerKey;
    /** 서버 팩을 쓰지 않으면 텍스처를 넣지 않음 (없는 모델은 보라색으로 보임) */
    private final boolean textured;

    private CustomItems(Map<String, Def> defs, Map<String, Extra> extras, NamespacedKey markerKey, boolean textured) {
        this.defs = defs;
        this.extras = extras;
        this.markerKey = markerKey;
        this.textured = textured;
    }

    @Override public Def get(String id) { return findById(defs, id); }

    static Def findById(Map<String, Def> defs, String id) {
        if (id == null) return null;
        Def exact = defs.get(id);
        if (exact != null) return exact;
        return defs.get(id.replace('_', '-'));
    }

    @Override public Collection<String> ids() { return Collections.unmodifiableSet(defs.keySet()); }

    public static CustomItems load(Logger log, ConfigurationSection s, Common common, boolean textured) {
        NamespacedKey markerKey = common.key("custom_item");
        if (s == null) return new CustomItems(Map.of(), Map.of(), markerKey, textured);
        Map<String, Def> map = new LinkedHashMap<>();
        Map<String, Extra> extras = new HashMap<>();
        for (String id : s.getKeys(false)) {
            ConfigurationSection e = s.getConfigurationSection(id);
            if (e == null) continue;
            try {
                Extra extra = Extra.parse(e);
                map.put(id, parseDef(id, e));
                extras.put(id, extra);
            } catch (RuntimeException ex) {
                log.warning("[items.yml] custom." + id + " 설정 오류: " + ex.getMessage());
            }
        }
        return new CustomItems(map, extras, markerKey, textured);
    }

    /** 이 아이템이 생기기 전에 만든 items.yml 에도 있도록 JAR의 기본 정의로 채움 */
    public static CustomItems loadWith(Logger log, ConfigurationSection yaml, Common common, boolean textured, String... builtin) {
        ConfigurationSection own = yaml.getConfigurationSection("custom");
        ConfigurationSection defaults = !(yaml instanceof org.bukkit.configuration.Configuration file) || file.getDefaults() == null ? null : file.getDefaults().getConfigurationSection("custom");
        CustomItems loaded = load(log, own, common, textured);
        if (own == null || defaults == null) return loaded;
        Map<String, Def> map = new LinkedHashMap<>(loaded.defs);
        Map<String, Extra> extras = new HashMap<>(loaded.extras);
        for (String id : builtin) {
            ConfigurationSection section = defaults.getConfigurationSection(id);
            if (section == null || findById(map, id) != null) continue;
            map.put(id, parseDef(id, section));
            extras.put(id, Extra.parse(section));
        }
        return new CustomItems(map, extras, loaded.markerKey, textured);
    }

    /** 만들 때만 적용하고 같은 아이템인지 판단할 때는 보지 않는 값 */
    private record Extra(Map<Enchantment, Integer> enchants, boolean unbreakable, int maxStack, ItemRarity rarity, boolean hide) {
        static Extra parse(ConfigurationSection s) {
            Map<Enchantment, Integer> enchants = new LinkedHashMap<>();
            ConfigurationSection list = s.getConfigurationSection("enchants");
            if (list != null) for (String name : list.getKeys(false)) {
                NamespacedKey key = NamespacedKey.fromString(name.toLowerCase(Locale.ROOT));
                Enchantment enchantment = key == null ? null : Registry.ENCHANTMENT.get(key);
                if (enchantment == null) throw new IllegalArgumentException("알 수 없는 인챈트: " + name);
                enchants.put(enchantment, Math.clamp(list.getInt(name, 1), 1, 255));
            }
            String rarity = s.getString("rarity", "");
            return new Extra(enchants, s.getBoolean("unbreakable", false), Math.clamp(s.getInt("max-stack-size", 0), 0, 99),
                    rarity.isBlank() ? null : ItemRarity.valueOf(rarity.trim().toUpperCase(Locale.ROOT)), s.getBoolean("hide-details", false));
        }

        void apply(SnowItem item) {
            enchants.forEach(item::enchant);
            if (unbreakable) item.unbreakable();
            if (maxStack > 0) item.maxStackSize(maxStack);
            if (rarity != null) item.rarity(rarity);
            if (hide) item.hideAll();
        }
    }

    public NamespacedKey markerKey() { return markerKey; }

    public Def parseInline(String id, ConfigurationSection s) {
        return parseDef(id, s);
    }

    /** 정의 한 개 읽기. costs 항목에 material 등을 직접 적은 "인라인 정의"에도 사용 */
    public static Def parseDef(String id, ConfigurationSection s) {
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
            if (model == null) throw new IllegalArgumentException("item-model 형식이 올바르지 않습니다: " + modelName);
        }

        String texture = s.getString("texture", "");
        texture = texture.isBlank() ? null : Textures.id(texture);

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
                s.getStringList("custom-model-data-strings"), model, texture, s.getBoolean("glow", false), match, pdc);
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
                        if (meta == null || !meta.hasItemModel() || !def.itemModel().equals(meta.getItemModel())) return false;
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
                    String want = Mini.plain(Mini.mm(def.name()));
                    String name = DarkforestImpl.get().platform().customName(meta);
                    if (name != null && !want.equals(Mini.plain(name))) return false;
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
        int size = Math.max(1, create(def, 1).getMaxStackSize());
        for (int left = amount; left > 0; left -= size) SnowItem.of(create(def, Math.min(left, size))).giveOrDrop(p);
    }

    // ------------------------------------------------------------ 생성
    public ItemStack create(Def def, int amount) {
        SnowItem item = SnowItem.of(def.material()).amount(Math.max(1, amount));
        if (def.name() != null) item.name(def.name());
        if (!def.lore().isEmpty()) item.lore(def.lore().toArray(String[]::new));
        if (!def.modelData().isEmpty()) {
            float[] values = new float[def.modelData().size()];
            for (int i = 0; i < values.length; i++) values[i] = def.modelData().get(i);
            item.customModelData(values);
        }
        if (!def.modelStrings().isEmpty()) item.customModelDataStrings(def.modelStrings().toArray(String[]::new));
        if (def.itemModel() != null) item.itemModel(def.itemModel().toString());
        else if (def.texture() != null && textured) item.texture(ItemTexture.fromId(def.texture()));
        if (def.glow()) item.glint(true);
        Extra extra = extras.get(def.id());
        if (extra != null) extra.apply(item);
        if (markerKey != null) item.data(markerKey, PersistentDataType.STRING, def.id());
        def.pdc().forEach((key, value) -> item.data(key, PersistentDataType.STRING, value));
        return item.build();
    }
}
