package io.github.lumpq.darkforest.core.item;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.cost.CustomItems;
import io.github.lumpq.darkforest.cost.CostItems;
import io.github.lumpq.darkforest.item.ItemApi;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.List;

/** {@link ItemApi} 구현입니다. 정의는 강화 비용 설정과 함께 다시 읽으므로 매번 현재 값을 사용합니다. */
public final class ItemApiImpl implements ItemApi {
    private final DarkforestImpl darkforest;

    public ItemApiImpl(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    private CustomItems items() { return darkforest.enhanceEngine().costs().items(); }

    @Override public Collection<String> ids() { return List.copyOf(items().ids()); }

    @Override
    public ItemStack create(String id, int amount) {
        CostItems.Def definition = items().get(id);
        return definition == null ? null : items().create(definition, amount);
    }

    @Override
    public String idOf(ItemStack item) {
        CustomItems items = items();
        for (String id : items.ids()) if (items.matches(items.get(id), item)) return id;
        return null;
    }

    @Override
    public boolean give(Player player, String id, int amount) {
        CostItems.Def definition = items().get(id);
        if (definition == null) return false;
        items().give(player, definition, amount);
        return true;
    }

    @Override
    public int count(Player player, String id) {
        CostItems.Def definition = items().get(id);
        return definition == null ? 0 : items().count(player, definition, -1);
    }
}
