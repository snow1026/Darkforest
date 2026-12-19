package io.github.lumpq.darkforest.enhance.skill;

import io.github.lumpq.darkforest.enhance.api.EnhanceSkill;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.plugin.Plugin;

/** 파괴 불가: 내구도가 닳지 않음. 강화 단계가 내려가거나 설정이 꺼지면 즉시 일반 아이템으로 돌아옴 */
public final class UnbreakableSkill extends EnhanceSkill implements Listener {
    public UnbreakableSkill(Plugin plugin) { super(plugin, "unbreakable"); }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(PlayerItemDamageEvent e) {
        if (active(e.getItem()) != null) e.setCancelled(true);
    }
}
