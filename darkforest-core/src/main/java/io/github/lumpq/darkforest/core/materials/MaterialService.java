package io.github.lumpq.darkforest.core.materials;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Notice;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** 강화석과 마법가루를 얻는 방법: 광물 채굴, 낚시, 제작. 장비 분해는 {@link DismantleGui}. 설정은 items.yml 의 materials */
public final class MaterialService implements Listener {
    static final String ROOT = "materials";

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final Notice notice;
    private final PlacedOres placed;
    private final Set<NamespacedKey> recipes = new HashSet<>();

    public MaterialService(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.notice = new Notice(plugin, ROOT + ".messages");
        this.placed = new PlacedOres(new NamespacedKey(plugin, "placed_ores"));
        reload();
    }

    Notice notice() { return notice; }

    private ConfigurationSection section(String path) { return plugin.getConfig().getConfigurationSection(ROOT + "." + path); }

    private boolean active(ConfigurationSection s) {
        return s != null && s.getBoolean("enabled", true) && (!s.getBoolean("only-during-game", false) || darkforest.game().isRunning());
    }

    // ------------------------------------------------------------ 채굴
    /** 재료가 나올 수 있는 광물인지 */
    private boolean ore(Material material) {
        ConfigurationSection drops = section("mining.drops");
        if (drops != null) for (String id : drops.getKeys(false)) if (drops.getDouble(id + ".chances." + material.name(), 0) > 0) return true;
        return false;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (ore(event.getBlockPlaced().getType())) placed.add(event.getBlockPlaced());
    }

    /** 피스톤으로 옮긴 광물은 놓은 것과 구별할 수 없으므로 모두 놓은 것으로 봄 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExtend(BlockPistonExtendEvent event) { moved(event.getBlocks(), event.getDirection()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRetract(BlockPistonRetractEvent event) { moved(event.getBlocks(), event.getDirection()); }

    private void moved(List<Block> blocks, BlockFace direction) {
        List<Block> ores = blocks.stream().filter(block -> ore(block.getType())).toList();
        ores.forEach(placed::remove);
        ores.forEach(block -> placed.add(block.getRelative(direction)));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!ore(block.getType())) return;
        boolean replaced = placed.remove(block);
        ConfigurationSection s = section("mining");
        Player player = event.getPlayer();
        if (replaced && !s.getBoolean("allow-placed", false) || !active(s) || player.getGameMode() != GameMode.SURVIVAL || !event.isDropItems()) return;
        ItemStack tool = player.getInventory().getItemInMainHand();
        var loot = block.getDrops(tool, player);
        if (loot.isEmpty()) return; // 이 광물을 캘 수 없는 도구
        // 섬세한 손길로 광물을 그대로 가져가면 나오지 않음. 고대 잔해처럼 원래 그대로 나오는 것은 제외
        if (!s.getBoolean("allow-silk-touch", false) && tool.containsEnchantment(Enchantment.SILK_TOUCH) && loot.stream().anyMatch(item -> item.getType() == block.getType())
                && block.getDrops(new ItemStack(Material.NETHERITE_PICKAXE), player).stream().noneMatch(item -> item.getType() == block.getType())) return;
        for (String id : s.getConfigurationSection("drops").getKeys(false)) {
            ConfigurationSection drop = s.getConfigurationSection("drops." + id);
            if (roll(drop.getDouble("chances." + block.getType().name(), 0))) found(player, id, amount(drop), "mined");
        }
    }

    // ------------------------------------------------------------ 낚시
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH) return;
        ConfigurationSection s = section("fishing");
        if (!active(s) || s.getBoolean("open-water-only", false) && !event.getHook().isInOpenWater()) return;
        for (String id : s.getConfigurationSection("drops").getKeys(false)) {
            ConfigurationSection drop = s.getConfigurationSection("drops." + id);
            if (roll(drop.getDouble("chance", 0))) found(event.getPlayer(), id, amount(drop), "fished");
        }
    }

    /** @param percent 0~100 */
    private static boolean roll(double percent) { return ThreadLocalRandom.current().nextDouble(100) < percent; }

    private static int amount(ConfigurationSection drop) {
        int min = Math.clamp(drop.getInt("min", 1), 1, 64);
        return ThreadLocalRandom.current().nextInt(min, Math.clamp(drop.getInt("max", min), min, 64) + 1);
    }

    /** 선물보관함을 쓰는 가문이면 보관함에, 아니면 인벤토리에 넣음 */
    private void found(Player player, String id, int amount, String message) {
        if (!darkforest.items().give(player, id, amount)) return;
        ItemStack sample = darkforest.items().create(id, 1);
        notice.send(player, message, Var.mini("item", TextUtil.effectiveName(sample)), Var.text("amount", amount));
    }

    // ------------------------------------------------------------ 제작
    /** 설정을 다시 읽은 뒤 호출. 조합법을 새로 등록 */
    public void reload() {
        shutdown();
        ConfigurationSection s = section("crafting");
        if (s == null || !s.getBoolean("enabled", true)) return;
        for (String id : s.getConfigurationSection("recipes").getKeys(false)) {
            ConfigurationSection recipe = s.getConfigurationSection("recipes." + id);
            if (recipe == null || !recipe.getBoolean("enabled", true)) continue;
            try {
                ShapedRecipe parsed = parse(id, recipe);
                if (Bukkit.addRecipe(parsed)) recipes.add(parsed.getKey());
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("[items.yml] materials.crafting.recipes." + id + " 이(가) 올바르지 않아 조합법을 등록하지 않았습니다: " + e.getMessage());
            }
        }
        for (Player player : Bukkit.getOnlinePlayers()) io.github.lumpq.darkforest.core.scheduler.Scheduler.runEntity(plugin, player, () -> player.discoverRecipes(recipes));
    }

    private ShapedRecipe parse(String id, ConfigurationSection s) {
        ItemStack result = darkforest.items().create(s.getString("result", id), Math.clamp(s.getInt("amount", 1), 1, 64));
        if (result == null) throw new IllegalArgumentException("result 아이템이 items.yml 의 custom 에 없습니다");
        List<String> shape = s.getStringList("shape");
        if (shape.isEmpty() || shape.size() > 3) throw new IllegalArgumentException("shape 는 1~3줄이어야 합니다");
        ShapedRecipe recipe = new ShapedRecipe(new NamespacedKey(plugin, "material_" + id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_")), result);
        recipe.shape(shape.toArray(String[]::new));
        String.join("", shape).chars().distinct().filter(symbol -> symbol != ' ').forEach(symbol -> {
            // 재질 여러 개를 적으면 그중 아무거나 사용
            String path = "ingredients." + (char) symbol;
            List<String> names = s.isList(path) ? s.getStringList(path) : List.of(s.getString(path, ""));
            List<Material> materials = new ArrayList<>();
            for (String name : names) {
                Material material = Material.matchMaterial(name);
                ItemStack custom = material == null ? darkforest.items().create(name, 1) : null;
                if (custom != null && names.size() == 1) {
                    recipe.setIngredient((char) symbol, new RecipeChoice.ExactChoice(custom));
                    return;
                }
                if (material == null || !material.isItem()) throw new IllegalArgumentException("'" + (char) symbol + "' 의 재료를 알 수 없습니다: " + name);
                materials.add(material);
            }
            recipe.setIngredient((char) symbol, new RecipeChoice.MaterialChoice(materials));
        });
        return recipe;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { event.getPlayer().discoverRecipes(recipes); }

    public void shutdown() {
        recipes.forEach(Bukkit::removeRecipe);
        recipes.clear();
    }
}
