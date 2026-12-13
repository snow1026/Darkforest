package io.github.lumpq.darkforest.enchant.api.event;

import io.github.lumpq.darkforest.enchant.Enchant;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** 인챈트를 굴린 직후(비용 차감 후)에 호출됩니다. getItem() 은 굴린 뒤 아이템의 복사본입니다. */
public final class EnchantRolledEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final ItemStack item;
    private final Enchant.RollResult result;

    public EnchantRolledEvent(@NotNull Player player, @NotNull ItemStack item, @NotNull Enchant.RollResult result) {
        super(player);
        this.item = item.clone();
        this.result = result;
    }

    public @NotNull ItemStack getItem() { return item.clone(); }

    /** 새로 붙은 인챈트 / 저주 / 슬롯 확장 여부 */
    public @NotNull Enchant.RollResult getResult() { return result; }

    @Override public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static @NotNull HandlerList getHandlerList() { return HANDLERS; }
}
