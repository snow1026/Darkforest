package io.github.lumpq.darkforest.core.common;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PatternsTest {
    @Test
    void globMatchesWildcardsWithoutMatchingOnlyPartOfName() {
        Pattern pattern = Patterns.glob("*_ore");

        assertTrue(Patterns.any(List.of(pattern), "iron_ore"));
        assertFalse(Patterns.any(List.of(pattern), "ore_iron"));
    }

    @Test
    void matchingIgnoresCase() {
        assertTrue(Patterns.any(List.of(Patterns.glob("wooden_*")), "Wooden_Sword"));
    }

    @Test
    void globTreatsRegexCharactersAsLiterals() {
        Pattern pattern = Patterns.glob("item.+*");

        assertTrue(Patterns.any(List.of(pattern), "ITEM.+_SWORD"));
        assertFalse(Patterns.any(List.of(pattern), "ITEMxx_SWORD"));
    }
}