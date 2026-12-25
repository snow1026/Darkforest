package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;

import java.util.List;

/** 제작대의 파일런 조합법. 파일런을 사용하는 동안 바닐라 신호기 조합법을 대신합니다. */
final class PylonRecipe {
    private static final NamespacedKey VANILLA = NamespacedKey.minecraft("beacon");

    private final DarkforestImpl darkforest;
    private final PylonService pylons;
    private final NamespacedKey key;
    private Recipe vanilla;
    private String applied = "";

    private final String path;
    /** 바닐라 신호기 조합법을 대신하는지 */
    private final boolean replaces;
    private final java.util.function.IntFunction<ItemStack> result;

    /** @param result 개수 → 만들어질 아이템. 만들 수 없으면 null */
    PylonRecipe(DarkforestImpl darkforest, PylonService pylons, String key, String path, boolean replaces, java.util.function.IntFunction<ItemStack> result) {
        this.darkforest = darkforest;
        this.pylons = pylons;
        this.key = new NamespacedKey(darkforest.plugin(), key);
        this.path = path;
        this.replaces = replaces;
        this.result = result;
    }

    NamespacedKey key() { return key; }

    /** 파일런 모듈을 쓰지 않으면 신호기 제작을 건드리지 않음 */
    boolean active() { return pylons.config().getBoolean("pylon.enabled", true) && darkforest.familyService().enabled(); }

    boolean craftable() { return pylons.config().getBoolean(path + ".enabled", true) && result.apply(1) != null; }

    int amount() { return Math.clamp(pylons.config().getInt(path + ".amount", 1), 1, 64); }

    /** 설정이 바뀐 경우에만 다시 등록 */
    void apply() {
        ConfigurationSection s = pylons.config().getConfigurationSection(path);
        String state = active() + ":" + (s == null ? "" : s.getValues(true).toString()) + ":" + result.apply(1);
        if (state.equals(applied)) return;
        restore();
        applied = state;
        if (!active() || s == null) return;
        ShapedRecipe recipe = null;
        if (craftable()) {
            try {
                recipe = parse(s);
            } catch (IllegalArgumentException e) {
                darkforest.plugin().getLogger().warning("[pylon.yml] " + path + " 이(가) 올바르지 않아 조합법을 등록하지 않았습니다: " + e.getMessage());
                return;
            }
        }
        if (replaces) {
            vanilla = Bukkit.getRecipe(VANILLA);
            if (vanilla != null) Bukkit.removeRecipe(VANILLA);
        }
        if (recipe != null) Bukkit.addRecipe(recipe);
    }

    private ShapedRecipe parse(ConfigurationSection s) {
        List<String> shape = s.getStringList("shape");
        if (shape.isEmpty() || shape.size() > 3) throw new IllegalArgumentException("shape 는 1~3줄이어야 합니다");
        ConfigurationSection ingredients = s.getConfigurationSection("ingredients");
        if (ingredients == null) throw new IllegalArgumentException("ingredients 가 없습니다");
        ShapedRecipe recipe = new ShapedRecipe(key, result.apply(amount()));
        recipe.shape(shape.toArray(String[]::new));
        String.join("", shape).chars().distinct().filter(symbol -> symbol != ' ').forEach(symbol -> {
            String name = ingredients.getString(String.valueOf((char) symbol), "");
            Material material = Material.matchMaterial(name);
            ItemStack custom = material == null ? darkforest.items().create(name, 1) : null;
            if (custom != null) recipe.setIngredient((char) symbol, new RecipeChoice.ExactChoice(custom));
            else if (material != null && material.isItem()) recipe.setIngredient((char) symbol, new RecipeChoice.MaterialChoice(material));
            else throw new IllegalArgumentException("'" + (char) symbol + "' 의 재료를 알 수 없습니다: " + name);
        });
        return recipe;
    }

    /** 등록한 조합법을 지우고 바닐라 신호기 조합법을 되돌림 */
    void restore() {
        applied = "";
        Bukkit.removeRecipe(key);
        if (vanilla != null && Bukkit.getRecipe(VANILLA) == null) Bukkit.addRecipe(vanilla);
        vanilla = null;
    }
}
