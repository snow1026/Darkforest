package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 미끼 파일런. 겉모습과 침입자에게 주는 효과가 진짜와 같지만 가문의 파일런으로 세지 않습니다. 부서져도 합병되지 않고, 부순 적에게
 * 함정 효과를 줍니다. 설정은 pylon.yml 의 pylon.decoy
 */
public final class DecoyService {
    public static final String ITEM = "decoy-pylon";

    private final DarkforestImpl darkforest;
    private final PylonService pylons;
    private final List<PylonData> decoys;

    DecoyService(DarkforestImpl darkforest, PylonService pylons) {
        this.darkforest = darkforest;
        this.pylons = pylons;
        this.decoys = new CopyOnWriteArrayList<>(pylons.state().decoys);
    }

    boolean enabled() { return pylons.config().getBoolean("pylon.decoy.enabled", true); }
    public List<PylonData> all() { return List.copyOf(decoys); }
    public List<PylonData> of(String family) { return decoys.stream().filter(decoy -> decoy.family.equalsIgnoreCase(family)).toList(); }

    PylonData at(Block block) {
        for (PylonData decoy : decoys) if (decoy.at(block)) return decoy;
        return null;
    }

    public boolean is(ItemStack item) { return ITEM.equals(darkforest.items().idOf(item)); }

    // ------------------------------------------------------------ 가짜 구역
    /** 구역 한 변의 절반. zone-size 가 0이면 그 가문의 진짜 파일런과 같음 */
    private double half(PylonData decoy) {
        double size = pylons.config().getDouble("pylon.decoy.zone-size", 0);
        return size > 0 ? size / 2 : pylons.half(decoy);
    }

    boolean fakes() { return enabled() && pylons.config().getBoolean("pylon.decoy.fake-zone", true); }

    /** 켜진 미끼의 구역에 있는 가문 이름(소문자) */
    Set<String> zonesAt(Location location) {
        Set<String> zones = new HashSet<>();
        if (fakes()) for (PylonData decoy : decoys) if (decoy.active && decoy.covers(location, half(decoy))) zones.add(PylonService.key(decoy.family));
        return zones;
    }

    /** 다른 가문의 미끼 구역인지. 진짜 파일런을 설치해 보는 것으로 미끼를 가려내지 못하게 함 */
    boolean blocks(Location location, String family) {
        return fakes() && decoys.stream().anyMatch(decoy -> !decoy.family.equalsIgnoreCase(family) && decoy.covers(location, half(decoy)));
    }

    // ------------------------------------------------------------ 설치
    /** @return 설치할 수 없는 이유(메시지 키). 설치할 수 있으면 null */
    String refusal(Player player, Block block) {
        if (!enabled()) return "decoy-disabled";
        FamilyData family = darkforest.familyService().familyOf(player.getUniqueId());
        if (family == null) return "no-family";
        if (pylons.config().getBoolean("pylon.decoy.leader-only", false) && !darkforest.familyService().isLeader(player.getUniqueId())) return "place-leader-only";
        String common = pylons.siteRefusal(block);
        if (common != null) return common;
        int limit = pylons.config().getInt("pylon.decoy.max-per-family", 2);
        if (limit > 0 && of(family.familyName()).size() >= limit) return "decoy-limit";
        Location center = block.getLocation().add(0.5, 0, 0.5);
        return pylons.enemyZone(center, family.familyName()) ? "place-enemy" : pylons.skyRefusal(block);
    }

    void placed(Player player, Block block) {
        FamilyData family = darkforest.familyService().familyOf(player.getUniqueId());
        if (family == null) return;
        PylonData decoy = new PylonData();
        decoy.family = family.familyName();
        decoy.world = block.getWorld().getName();
        decoy.x = block.getX();
        decoy.y = block.getY();
        decoy.z = block.getZ();
        decoy.placedBy = player.getUniqueId().toString();
        decoy.placedAt = OffsetDateTime.now().toString();
        decoys.add(decoy);
        save();
        if (pylons.config().getBoolean("pylon.barrier", true)) pylons.barrier(decoy, true);
        pylons.announce(family, decoy, "decoy-placed", Var.text("player", pylons.nameOf(player)));
        pylons.record(decoy.family, "decoy-placed", pylons.nameOf(player), "", decoy.coordinates());
    }

    private void save() {
        synchronized (pylons.state()) {
            pylons.state().decoys = new ArrayList<>(decoys);
        }
        pylons.save();
    }

    // ------------------------------------------------------------ 파괴
    /** 우리 가문은 누구나 회수할 수 있고, 적에게는 진짜 파일런과 같은 조건을 적용 */
    String breakRefusal(Player player, PylonData decoy) {
        FamilyData family = darkforest.familyService().familyOf(player.getUniqueId());
        return family != null && family.familyName().equalsIgnoreCase(decoy.family) ? null : pylons.breakRefusal(player, decoy);
    }

    /** breaker가 null이면 관리자나 외부 원인으로 사라진 것 */
    void destroy(PylonData decoy, Player breaker) {
        if (!decoys.remove(decoy)) return;
        save();
        pylons.barrier(decoy, false);
        FamilyData owner = darkforest.familyService().store().byName(decoy.family);
        FamilyData attacker = breaker == null ? null : darkforest.familyService().familyOf(breaker.getUniqueId());
        boolean enemy = breaker != null && (attacker == null || !attacker.familyName().equalsIgnoreCase(decoy.family));
        Location location = decoy.location();
        if (breaker != null && !enemy && location != null && breaker.getGameMode() != GameMode.CREATIVE) {
            ItemStack item = darkforest.items().create(ITEM, 1);
            if (item != null) location.getWorld().dropItemNaturally(location.clone().add(0.5, 0.5, 0.5), item);
        }
        Var[] vars = {Var.text("player", breaker == null ? "-" : pylons.nameOf(breaker)), Var.text("attacker", attacker == null ? "-" : attacker.familyName()), Var.text("family", decoy.family)};
        if (owner != null) pylons.announce(owner, decoy, enemy ? "decoy-destroyed" : "decoy-removed", vars);
        if (!enemy) return;
        pylons.record(decoy.family, "decoy-destroyed", pylons.nameOf(breaker), attacker == null ? "" : attacker.familyName(), decoy.coordinates());
        pylons.notice().send(breaker, "decoy-broken", vars);
        int ticks = (int) Math.min(Integer.MAX_VALUE, Durations.parse(pylons.config().getString("pylon.decoy.trap.duration", "1m"), Duration.ZERO).toMillis() / 50);
        if (ticks > 0) breaker.addPotionEffects(pylons.effects(pylons.config().getStringList("pylon.decoy.trap.effects"), List.of(), ticks));
        String sound = pylons.config().getString("pylon.decoy.trap.sound", "");
        if (location != null && !sound.isBlank()) location.getWorld().playSound(location, sound, 1f, 1f);
    }

    /** 명령어나 관리자 화면에서 제거. 블록도 지움 */
    public void remove(PylonData decoy) {
        Location location = decoy.location();
        destroy(decoy, null);
        if (location != null) Scheduler.runAt(darkforest.plugin(), location, () -> {
            if (location.getBlock().getType() == Material.BEACON) location.getBlock().setType(Material.AIR);
        });
    }

    // ------------------------------------------------------------ 주기 작업과 가문 변경
    void tick() {
        for (PylonData decoy : decoys) {
            Location location = decoy.location();
            if (location != null && location.getWorld().isChunkLoaded(decoy.x >> 4, decoy.z >> 4)) Scheduler.runAt(darkforest.plugin(), location, () -> check(decoy, location));
        }
    }

    private void check(PylonData decoy, Location location) {
        if (!decoys.contains(decoy)) return;
        if (location.getBlock().getType() != Material.BEACON) {
            destroy(decoy, null);
            return;
        }
        boolean active = !pylons.config().getBoolean("pylon.decoy.require-base", true)
                || location.getBlock().getState() instanceof Beacon beacon && beacon.getTier() >= Math.max(1, pylons.config().getInt("pylon.required-tier", 1));
        if (active == decoy.active) return;
        decoy.active = active;
        save();
    }

    void clear() { for (PylonData decoy : decoys) remove(decoy); }
    void removed(String family) { for (PylonData decoy : of(family)) remove(decoy); }

    void merged(String kept, String absorbed) {
        for (PylonData decoy : of(absorbed)) decoy.family = kept;
        save();
    }

    /** 백업에서 가문을 되돌릴 때, 지금도 남아 있는 미끼의 주인을 되돌림 */
    void restore(String family, List<PylonData> old) {
        for (PylonData before : old) if (before.family.equalsIgnoreCase(family)) for (PylonData decoy : decoys) if (decoy.id.equals(before.id)) decoy.family = family;
        save();
    }
}
