package com.y271727uy.FRMC.integration.embeddium.perf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GlBlitAndBatchCacheTest {
    @Test
    void detectsLegacyIntelGen75OrOlderWithoutFlaggingModernIntel() {
        assertTrue(GlBlitCompat.isLegacyIntelGen75OrOlder("intel(r) hd graphics 4000"));
        assertTrue(GlBlitCompat.isLegacyIntelGen75OrOlder("intel(r) hd graphics 4600"));
        assertTrue(GlBlitCompat.isLegacyIntelGen75OrOlder("intel(r) iris pro graphics 5200"));
        assertTrue(GlBlitCompat.isLegacyIntelGen75OrOlder("mesa dri intel(r) haswell desktop"));
        assertTrue(GlBlitCompat.isLegacyIntelGen75OrOlder("intel(r) hd graphics"));

        assertFalse(GlBlitCompat.isLegacyIntelGen75OrOlder("intel(r) hd graphics 530"));
        assertFalse(GlBlitCompat.isLegacyIntelGen75OrOlder("intel(r) hd graphics 5300"));
        assertFalse(GlBlitCompat.isLegacyIntelGen75OrOlder("intel(r) uhd graphics 630"));
        assertFalse(GlBlitCompat.isLegacyIntelGen75OrOlder("intel(r) iris(r) xe graphics"));
        assertFalse(GlBlitCompat.isLegacyIntelGen75OrOlder("nvidia geforce rtx 4070"));
    }

    @Test
    void computesRegionSectionBitmaskAcrossAllFourWords() {
        byte[] sections = {0, 63, 64, (byte) 129, (byte) 255};
        long[] mask = new long[4];
        RegionBatchCache.computeSectionMask(sections, sections.length, mask);

        assertArrayEquals(
            new long[]{
                1L | (1L << 63),
                1L,
                1L << 1,
                1L << 63
            },
            mask
        );
    }
}
