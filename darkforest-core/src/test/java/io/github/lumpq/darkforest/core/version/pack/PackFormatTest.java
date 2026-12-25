package io.github.lumpq.darkforest.core.version.pack;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PackFormatTest {
    @Test
    void parsesMajorAndMinorFormatNumbers() {
        assertEquals(new PackFormat(97, 1), PackFormat.fromNumber(97.1));
        assertEquals(new PackFormat(97, null), PackFormat.fromNumber(97));
    }

    @Test
    void rejectsUnsupportedPrecisionAndNonFiniteValues() {
        assertThrows(IllegalArgumentException.class, () -> PackFormat.fromNumber(97.15));
        assertThrows(IllegalArgumentException.class, () -> PackFormat.fromNumber(Double.NaN));
    }
}