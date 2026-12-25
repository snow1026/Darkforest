package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.pylon.PylonFeature;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 가문의 선물보관함입니다. 강화석과 마법가루를 얻으면 인벤토리 대신 여기에 모입니다.
 *
 * <p>보상으로 새로 생긴 아이템에만 표시를 붙여 구분하므로, 보관함에서 꺼낸 아이템을 떨어뜨려 구성원에게 나눠 주어도
 * 다시 빨려 들어가지 않습니다.
 */
public final class GiftBox {
    private final DarkforestImpl darkforest;
    private final PylonService pylons;
    private final NamespacedKey rewardKey;

    GiftBox(DarkforestImpl darkforest, PylonService pylons) {
        this.darkforest = darkforest;
        this.pylons = pylons;
        this.rewardKey = new NamespacedKey(darkforest.plugin(), "gift_reward");
    }

    public List<String> ids() { return pylons.config().getStringList("pylon.gift-box.items"); }

    boolean stores(String id) {
        return pylons.feature(PylonFeature.GIFT) && pylons.config().getBoolean("pylon.gift-box.enabled", true) && pylons.enabled() && ids().contains(id.replace('_', '-'));
    }

    /** @return 플레이어의 가문 보관함에 넣었으면 true. false면 평소처럼 직접 지급해야 함 */
    public boolean deposit(Player player, String id, int amount) {
        if (amount <= 0 || !stores(id)) return false;
        FamilyData family = darkforest.familyService().familyOf(player.getUniqueId());
        if (family == null) return false;
        String item = id.replace('_', '-');
        add(family.familyName(), item, amount);
        ItemStack sample = darkforest.items().create(item, 1);
        pylons.notice().send(player, "gift-stored", Var.mini("item", sample == null ? item : io.github.lumpq.darkforest.core.util.TextUtil.effectiveName(sample)), Var.text("amount", amount));
        return true;
    }

    void add(String family, String item, int amount) {
        synchronized (pylons.state()) {
            pylons.state().gifts.computeIfAbsent(PylonService.key(family), key -> new HashMap<>()).merge(item, amount, Integer::sum);
        }
        pylons.save();
    }

    public int amount(String family, String id) {
        synchronized (pylons.state()) {
            return pylons.state().gifts.getOrDefault(PylonService.key(family), Map.of()).getOrDefault(id, 0);
        }
    }

    /** @return 실제로 꺼낸 개수 */
    int withdraw(String family, String id, int amount) {
        int taken;
        synchronized (pylons.state()) {
            taken = Math.min(amount, amount(family, id));
            if (taken <= 0) return 0;
            pylons.state().gifts.get(PylonService.key(family)).merge(id, -taken, Integer::sum);
        }
        pylons.save();
        return taken;
    }

    // ------------------------------------------------------------ 보상 표시
    /** 바닥이나 상자에 놓이는 보상에 표시. 줍거나 꺼내면 보관함으로 들어감 */
    public ItemStack mark(String id, ItemStack item) {
        if (stores(id)) ItemUtil.editMeta(item, meta -> meta.getPersistentDataContainer().set(rewardKey, PersistentDataType.STRING, id));
        return item;
    }

    private String marked(ItemStack item) {
        if (ItemUtil.isEmpty(item) || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(rewardKey, PersistentDataType.STRING);
    }

    /** @return 보관함에 넣었으면 null, 표시가 없으면 그대로, 넣을 수 없으면 표시를 지운 아이템 */
    ItemStack collect(Player player, ItemStack item) {
        String id = marked(item);
        if (id == null) return item;
        if (deposit(player, id, item.getAmount())) return null;
        ItemStack plain = item.clone();
        ItemUtil.editMeta(plain, meta -> meta.getPersistentDataContainer().remove(rewardKey));
        return plain;
    }

    /** 상자에서 꺼낸 보상을 정리 */
    void sweep(Player player) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (marked(contents[slot]) != null) player.getInventory().setItem(slot, collect(player, contents[slot]));
        }
    }
}
