package io.github.lumpq.darkforest.pack.adapter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PackFormatTest {
    @Test
    void parsesMajorAndMinorFormatNumbers() {
        assertEquals(new PackFormatAdapter.Format(97, 1), PackFormatAdapter.Format.fromNumber(97.1));
        assertEquals(new PackFormatAdapter.Format(97, null), PackFormatAdapter.Format.fromNumber(97));
    }

    @Test
    void rejectsUnsupportedPrecisionAndNonFiniteValues() {
        assertThrows(IllegalArgumentException.class, () -> PackFormatAdapter.Format.fromNumber(97.15));
        assertThrows(IllegalArgumentException.class, () -> PackFormatAdapter.Format.fromNumber(Double.NaN));
    }
}