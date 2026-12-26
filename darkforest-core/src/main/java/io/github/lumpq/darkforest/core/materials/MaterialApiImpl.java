package io.github.lumpq.darkforest.core.materials;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.material.MaterialApi;
import io.github.lumpq.darkforest.material.MaterialSource;
import io.github.lumpq.darkforest.material.MaterialYield;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** {@link MaterialApi} 구현입니다. 모듈이 시작되지 않았으면 모두 꺼진 것으로 동작합니다. */
public final class MaterialApiImpl implements MaterialApi {
    private final DarkforestImpl darkforest;

    public MaterialApiImpl(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    @Override public boolean isEnabled(MaterialSource source) { return darkforest.materialService() != null && darkforest.materialService().active(source); }

    @Override
    public MaterialYield dismantle(ItemStack item) {
        DismantleGui.Yield out = darkforest.dismantle() == null ? null : darkforest.dismantle().preview(item);
        return out == null ? null : new MaterialYield(out.id(), out.amount());
    }

    @Override public int huntingLeft(Player player, String itemId) { return darkforest.materialService() == null ? 0 : darkforest.materialService().left(player.getUniqueId(), itemId); }

    @Override
    public boolean openDismantle(Player player) {
        if (darkforest.dismantle() == null || !isEnabled(MaterialSource.DISMANTLING)) return false;
        darkforest.dismantle().open(player);
        return true;
    }
}
