package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.cost.CostItems;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertSame;

class CustomItemsTest {
    @Test
    void resolvesUnderscoreAliasForHyphenatedId() {
        CostItems.Def definition = new CostItems.Def("enchant-dust", null, null, List.of(), List.of(),
                List.of(), null, null, false, EnumSet.noneOf(CostItems.MatchPart.class), Map.of());

        assertSame(definition, CustomItems.findById(Map.of("enchant-dust", definition), "enchant_dust"));
    }
}