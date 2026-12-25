package io.github.lumpq.darkforest.platform.paper;

import io.papermc.paper.event.packet.UncheckedSignChangeEvent;
import io.papermc.paper.math.Position;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** 플레이어에게만 보이는 가상 표지판으로 글을 입력받습니다. 월드의 블록은 바뀌지 않습니다. */
final class PaperSignInput implements Listener {
    private record Pending(Location at, Consumer<List<String>> done) {}

    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    void open(Player player, List<String> lines, Consumer<List<String>> done) {
        // 화면에 띄지 않도록 발밑의 땅속에 표시. 너무 멀면 클라이언트가 창을 닫음
        Location at = player.getLocation().getBlock().getLocation();
        at.setY(at.getBlockY() - 4 > player.getWorld().getMinHeight() ? at.getBlockY() - 4 : at.getBlockY() + 3);
        pending.put(player.getUniqueId(), new Pending(at, done));
        player.sendBlockChange(at, Material.OAK_SIGN.createBlockData());
        player.sendSignChange(at, lines.stream().map(line -> (Component) Component.text(line)).toList());
        player.openVirtualSign(Position.block(at), Side.FRONT);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEdit(UncheckedSignChangeEvent event) {
        Player player = event.getPlayer();
        Pending entry = pending.get(player.getUniqueId());
        if (entry == null) return;
        var at = event.getEditedBlockPosition();
        if (at.blockX() != entry.at.getBlockX() || at.blockY() != entry.at.getBlockY() || at.blockZ() != entry.at.getBlockZ()) return;
        event.setCancelled(true);
        pending.remove(player.getUniqueId());
        if (entry.at.getWorld().equals(player.getWorld())) player.sendBlockChange(entry.at, entry.at.getBlock().getBlockData());
        entry.done.accept(event.lines().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { pending.remove(event.getPlayer().getUniqueId()); }
}
