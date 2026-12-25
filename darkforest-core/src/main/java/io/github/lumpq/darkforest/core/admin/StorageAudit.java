package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.pylon.PylonData;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 관리자가 파일런 창고를 열어 보고 고칠 때, 넣고 뺀 아이템을 기록합니다. 가문 구성원과 같은 창을 쓰므로 아이템이 복사되지 않습니다. */
public final class StorageAudit implements Listener {
    private record Session(String pylon, String family, Map<String, Integer> before) {}

    private final DarkforestImpl darkforest;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    public StorageAudit(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    public void open(Player admin, PylonData pylon) {
        sessions.put(admin.getUniqueId(), new Session(pylon.id(), pylon.family(), count(admin)));
        darkforest.pylonService().storage().openFor(admin, pylon);
        darkforest.audit().add(AuditLog.Type.STORAGE, admin, pylon.family() + " 가문의 파일런 창고를 엶");
    }

    /** 커서에 든 아이템까지 센 개수. 이름이 같은 아이템은 함께 셈 */
    private Map<String, Integer> count(Player player) {
        Map<String, Integer> out = new HashMap<>();
        List<ItemStack> items = new ArrayList<>(List.of());
        for (ItemStack item : player.getInventory().getContents()) items.add(item);
        items.add(player.getItemOnCursor());
        for (ItemStack item : items) {
            if (ItemUtil.isEmpty(item)) continue;
            String id = darkforest.items().idOf(item);
            out.merge(id == null ? item.getType().name().toLowerCase(java.util.Locale.ROOT) : id, item.getAmount(), Integer::sum);
        }
        return out;
    }

    /** @return 바뀐 것이 없으면 빈 문자열. 관리자의 인벤토리가 늘었으면 뺀 것 */
    static String changes(Map<String, Integer> before, Map<String, Integer> after) {
        Set<String> names = new LinkedHashSet<>(new java.util.TreeSet<>(before.keySet()));
        names.addAll(new java.util.TreeSet<>(after.keySet()));
        List<String> taken = new ArrayList<>();
        List<String> put = new ArrayList<>();
        for (String name : names) {
            int difference = after.getOrDefault(name, 0) - before.getOrDefault(name, 0);
            if (difference > 0) taken.add(name + " " + difference);
            if (difference < 0) put.add(name + " " + -difference);
        }
        return (taken.isEmpty() ? "" : "뺌: " + String.join(", ", taken)) + (taken.isEmpty() || put.isEmpty() ? "" : " / ") + (put.isEmpty() ? "" : "넣음: " + String.join(", ", put));
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player admin) || !sessions.containsKey(admin.getUniqueId())) return;
        // 쪽을 넘길 때도 닫힘 이벤트가 나므로 다음 틱에 창고를 떠났는지 확인
        Scheduler.runEntity(darkforest.plugin(), admin, () -> finish(admin), () -> sessions.remove(admin.getUniqueId()));
    }

    private void finish(Player admin) {
        if (darkforest.pylonService().storage().viewing(admin)) return;
        Session session = sessions.remove(admin.getUniqueId());
        if (session == null) return;
        String changes = changes(session.before(), count(admin));
        if (!changes.isEmpty()) darkforest.audit().add(AuditLog.Type.STORAGE, admin, session.family() + " 가문의 파일런 창고: " + changes);
    }
}
