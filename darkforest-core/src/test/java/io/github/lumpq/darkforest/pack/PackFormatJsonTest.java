package io.github.lumpq.darkforest.pack;

import io.github.lumpq.darkforest.pack.adapter.PackFormatAdapter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PackFormatJsonTest {
    @Test
    void serializesMinorFormatAsTupleAndWholeMajorAsInteger() {
        assertEquals("[97,1]", PackBuilder.formatJson(new PackFormatAdapter.Format(97, 1)).toString());
        assertEquals("97", PackBuilder.formatJson(new PackFormatAdapter.Format(97, null)).toString());
    }
}