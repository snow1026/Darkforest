package io.github.lumpq.darkforest.common.cost;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** Read-only view of configured custom-item definitions passed to a {@link CostType}. */
public interface CostItems {
    Def get(String id);

    Collection<String> ids();

    enum MatchPart { MATERIAL, CUSTOM_MODEL_DATA, ITEM_MODEL, MARKER, NAME, PDC }

    record Def(String id, Material material, String name, List<String> lore,
               List<Float> modelData, List<String> modelStrings, NamespacedKey itemModel,
               boolean glow, EnumSet<MatchPart> match, Map<NamespacedKey, String> pdc) {}
}
