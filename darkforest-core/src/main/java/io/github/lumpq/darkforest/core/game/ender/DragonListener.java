package io.github.lumpq.darkforest.core.game.ender;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.cost.CustomItems;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.cost.CostItems;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.DragonFireball;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** 드래곤 브레스/공격력/처치 보상/구조물 전리품/엔드 폐쇄 */
public final class DragonListener implements Listener {

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final EndAccess access;
    private final ThreadLocal<Boolean> spawningExtra = ThreadLocal.withInitial(() -> false); // 추가 발사체가 다시 이벤트를 일으키는 재귀 방지

    public DragonListener(DarkforestImpl darkforest, EndAccess access) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.access = access;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreath(EntitySpawnEvent e) {
        if (spawningExtra.get()) return;
        if (!(e.getEntity() instanceof DragonFireball base) || !(base.getShooter() instanceof EnderDragon)) return;

        var cfg = plugin.getConfig();
        int count = cfg.getInt("dragon.breath.count", 1);
        if (count <= 1) return;
        double spread = Math.toRadians(cfg.getDouble("dragon.breath.spread-degrees", 12.0));

        Vector dir = base.getAcceleration();
        if (dir.lengthSquared() < 1e-6) dir = base.getVelocity().clone();
        if (dir.lengthSquared() < 1e-6) return;
        final Vector baseDir = dir.clone();
        final Vector baseVel = base.getVelocity().clone();

        spawningExtra.set(true);
        try {
            for (int i = 1; i < count; i++) {
                double angle = spread * ((double) (i + 1) / 2) * (i % 2 == 1 ? 1 : -1);
                Vector d = baseDir.clone().rotateAroundY(angle);
                Vector v = baseVel.clone().rotateAroundY(angle);
                base.getWorld().spawn(base.getLocation(), DragonFireball.class, f -> {
                    f.setShooter(base.getShooter());
                    f.setDirection(d);
                    f.setVelocity(v);
                });
            }
        } finally {
            spawningExtra.set(false);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDragonHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof EnderDragon)) return;
        double dmg = plugin.getConfig().getDouble("dragon.attack-damage", -1);
        if (dmg >= 0) e.setDamage(dmg);
    }

    @EventHandler
    public void onDragonDeath(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof EnderDragon dragon)) return;
        var cfg = plugin.getConfig();
        if (cfg.getBoolean("dragon.rewards.enabled", true)) {
            dropDragonRewards(dragon);
            if (cfg.getBoolean("dragon.rewards.replace-experience", true)) e.setDroppedExp(0);
        }
        if (!cfg.getBoolean("end-close.enabled", true)) return;

        Duration delay = Durations.parse(cfg.getString("end-close.delay", "1m"), Duration.ofMinutes(1));
        access.scheduleDragonClose(delay);
        var time = Var.text("time", Durations.format(delay));
        World world = dragon.getWorld();
        Scheduler.runGlobal(plugin, () -> Bukkit.getOnlinePlayers().forEach(player ->
                Scheduler.runEntity(plugin, player, () -> {
                    if (player.getWorld() == world) darkforest.send(player, "dragon-killed-closing", time);
                })));
    }

    @EventHandler(ignoreCancelled = true)
    public void onDragonSpawn(EntitySpawnEvent e) {
        if (!(e.getEntity() instanceof EnderDragon)) return;
        if (plugin.getConfig().getBoolean("end-close.reopen-on-respawn", true)) access.clearDragonClose();
    }

    @EventHandler(ignoreCancelled = true)
    public void onStructureLoot(LootGenerateEvent e) {
        var cfg = plugin.getConfig().getConfigurationSection("structure-loot");
        if (cfg == null || !cfg.getBoolean("enabled", true) || e.isPlugin()) return;
        if (!e.getLootTable().getKey().getKey().startsWith("chests/")) return;

        CustomItems items = darkforest.enhanceEngine().costs().items();
        addStructureLoot(e, cfg, items, "enchant-dust", 12);
        addStructureLoot(e, cfg, items, "enhance-stone", 10);
    }

    private void addStructureLoot(LootGenerateEvent event, org.bukkit.configuration.ConfigurationSection cfg,
                                  CustomItems items, String id, int defaultMax) {
        var section = cfg.getConfigurationSection(id);
        if (section == null || !section.getBoolean("enabled", true)) return;
        CostItems.Def definition = items.get(id);
        if (definition == null) return;

        double chance = Math.clamp(section.getDouble("chance", 0.2), 0.0, 1.0);
        int stackLimit = Math.max(1, definition.material().getMaxStackSize());
        int min = Math.clamp(section.getInt("min-amount", 1), 1, stackLimit);
        int max = Math.clamp(section.getInt("max-amount", defaultMax), min, stackLimit);
        int maxStacks = Math.clamp(section.getInt("max-stacks", 2), 0, 2);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < maxStacks; i++) {
            if (random.nextDouble() < chance) {
                int amount = random.nextInt(min, max + 1);
                // 상자를 연 사람의 가문 선물보관함으로 바로 보냄
                if (event.getEntity() instanceof Player player && darkforest.pylonService() != null
                        && darkforest.pylonService().gifts().deposit(player, id, amount)) continue;
                event.getLoot().add(reward(id, items.create(definition, amount)));
            }
        }
    }

    /** 무작위로 정한 총 가치만큼 아이템을 골라 주변에 흩뿌림 */
    private void dropDragonRewards(EnderDragon dragon) {
        CustomItems items = darkforest.enhanceEngine().costs().items();
        ConfigurationSection cfg = plugin.getConfig().getConfigurationSection("dragon.rewards");
        ConfigurationSection prices = cfg == null ? null : cfg.getConfigurationSection("items");
        if (prices == null) return;
        List<DragonRewards.Entry> entries = new ArrayList<>();
        for (String id : prices.getKeys(false)) {
            if (items.get(id) == null) plugin.getLogger().warning("[world.yml] dragon.rewards.items: items.yml 에 없는 아이템입니다: " + id);
            else entries.add(new DragonRewards.Entry(items.get(id).id(), prices.getDouble(id + ".price"), prices.getDouble(id + ".weight", 1)));
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double min = Math.max(0, cfg.getDouble("value.min", 0));
        double max = Math.max(min, cfg.getDouble("value.max", 1_000_000));
        Map<String, Integer> amounts = DragonRewards.pick(min + random.nextDouble() * (max - min), entries, Math.clamp(cfg.getInt("max-items", 640), 0, 10_000), random);
        int piles = Math.clamp(cfg.getInt("piles", 14), 1, 200);

        Location death = dragon.getLocation().clone();
        World world = dragon.getWorld();
        var battle = world.getEnderDragonBattle();
        Location portal = battle == null ? null : battle.getEndPortalLocation();
        double startAngle = random.nextDouble(Math.PI * 2);
        int index = 0;
        for (Map.Entry<String, Integer> amount : amounts.entrySet()) {
            CostItems.Def definition = items.get(amount.getKey());
            for (int count : DragonRewards.split(amount.getValue(), piles)) {
                for (int left = count; left > 0; left -= definition.material().getMaxStackSize()) {
                    index = dropReward(world, death, portal, definition, Math.min(left, definition.material().getMaxStackSize()), startAngle, index);
                }
            }
        }
    }

    private int dropReward(World world, Location death, Location portal, CostItems.Def definition,
                           int amount, double startAngle, int index) {
        double angle = startAngle + index * (Math.PI * (3 - Math.sqrt(5)));
        double radius = Math.max(0, plugin.getConfig().getDouble("dragon.rewards.radius", 4.5)) + (index % 4) * 0.7;
        Location drop = death.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
        if (portal != null && Math.hypot(drop.getX() - portal.getX(), drop.getZ() - portal.getZ()) < 4.5) {
            double push = Math.atan2(drop.getZ() - portal.getZ(), drop.getX() - portal.getX());
            drop.setX(portal.getX() + Math.cos(push) * 4.5);
            drop.setZ(portal.getZ() + Math.sin(push) * 4.5);
        }
        world.dropItemNaturally(drop, reward(definition.id(), darkforest.enhanceEngine().costs().items().create(definition, amount)));
        return index + 1;
    }

    /** 가문 구성원이 얻으면 선물보관함으로 들어가도록 표시 */
    private ItemStack reward(String id, ItemStack item) {
        return darkforest.pylonService() == null ? item : darkforest.pylonService().gifts().mark(id, item);
    }
}
