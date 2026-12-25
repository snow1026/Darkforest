package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.pylon.Pylon;
import io.github.lumpq.darkforest.pylon.PylonApi;
import io.github.lumpq.darkforest.pylon.PylonButton;
import io.github.lumpq.darkforest.pylon.PylonFeature;
import io.github.lumpq.darkforest.pylon.PylonRecord;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** {@link PylonApi} 구현입니다. 모듈이 시작되지 않았으면 파일런이 없는 것으로 동작합니다. */
public final class PylonApiImpl implements PylonApi {
    private final DarkforestImpl darkforest;
    private final Map<String, PylonButton> buttons = new ConcurrentHashMap<>();

    public PylonApiImpl(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    @Override public boolean isEnabled() { return darkforest.pylonService() != null && darkforest.pylonService().enabled(); }

    @Override
    public Collection<Pylon> all() {
        return darkforest.pylonService() == null ? List.of() : darkforest.pylonService().all().stream().map(PylonService::view).toList();
    }

    @Override
    public Collection<Pylon> of(String family) {
        return darkforest.pylonService() == null ? List.of() : darkforest.pylonService().of(family).stream().map(PylonService::view).toList();
    }

    @Override
    public Optional<Pylon> at(Block block) {
        return darkforest.pylonService() == null ? Optional.empty() : Optional.ofNullable(darkforest.pylonService().at(block)).map(PylonService::view);
    }

    @Override
    public Set<String> zonesAt(Location location) {
        return darkforest.pylonService() == null ? Set.of() : Set.copyOf(darkforest.pylonService().zonesAt(location));
    }

    @Override public ItemStack createItem(int amount) { return darkforest.pylonService() == null ? null : darkforest.pylonService().item(Math.max(1, amount)); }

    @Override public boolean isFeatureEnabled(PylonFeature feature) { return darkforest.pylonService() != null && darkforest.pylonService().feature(feature); }

    @Override
    public boolean openMenu(Player player, Pylon pylon) {
        PylonData data = data(pylon);
        return data != null && darkforest.pylonMenus().openMain(player, data);
    }

    @Override
    public void registerButton(PylonButton button) {
        Objects.requireNonNull(button.owner(), "owner");
        buttons.put(key(button), button);
    }

    @Override public boolean unregisterButton(PylonButton button) { return buttons.remove(key(button), button); }

    @Override
    public List<ItemStack> storage(Pylon pylon) {
        PylonData data = data(pylon);
        return data == null ? List.of() : darkforest.pylonService().storage().contents(data.id);
    }

    @Override public int gifts(String family, String item) { return darkforest.pylonService() == null ? 0 : darkforest.pylonService().gifts().amount(family, item); }

    @Override
    public boolean addGift(String family, String item, int amount) {
        if (amount < 1 || darkforest.familyService() == null || darkforest.familyService().store().byName(family) == null
                || darkforest.pylonService() == null || !darkforest.pylonService().gifts().stores(item)) return false;
        darkforest.pylonService().gifts().add(family, item, amount);
        return true;
    }

    @Override public List<PylonRecord> log(String family) { return darkforest.pylonService() == null ? List.of() : darkforest.pylonService().log(family); }

    @Override public int lost(String family) { return darkforest.pylonService() == null ? 0 : darkforest.pylonService().lost(family); }

    @Override
    public Map<String, Integer> upgrades(Pylon pylon) {
        PylonData data = data(pylon);
        return data == null ? Map.of() : darkforest.pylonService().upgrades().owned(data);
    }

    private PylonData data(Pylon pylon) { return darkforest.pylonService() == null ? null : darkforest.pylonService().byId(pylon.id().toString()); }
    private static String key(PylonButton button) { return button.owner().getName() + ":" + button.id(); }
    Collection<PylonButton> buttons() { return buttons.values(); }

    /** 소유한 플러그인이 꺼질 때 호출 */
    public void unregisterAll(Plugin owner) { buttons.values().removeIf(button -> button.owner() == owner); }
}
