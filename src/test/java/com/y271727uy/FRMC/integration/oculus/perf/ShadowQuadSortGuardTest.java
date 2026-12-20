package com.y271727uy.FRMC.integration.oculus.perf;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShadowQuadSortGuardTest {
    @Test
    void treatsFallbackShadowProgramWithoutCustomSourceAsBlendDisabled() {
        assertTrue(ShadowQuadSortGuard.isShadowBlendDisabled(null));
        assertTrue(ShadowQuadSortGuard.isShadowBlendProvablyDisabled(false, true, new int[]{0}, false, true));
    }

    @Test
    void skipsSortWhenNoColorDrawBuffersAreWritten() {
        assertTrue(ShadowQuadSortGuard.isShadowBlendProvablyDisabled(true, false, new int[0], false, true));
        assertTrue(ShadowQuadSortGuard.isShadowBlendProvablyDisabled(true, false, null, false, true));
    }

    @Test
    void respectsGlobalAndPerBufferBlendModes() {
        assertTrue(ShadowQuadSortGuard.isShadowBlendProvablyDisabled(true, false, new int[]{0}, true, false));
        assertFalse(ShadowQuadSortGuard.isShadowBlendProvablyDisabled(true, false, new int[]{0}, true, true));
        assertFalse(ShadowQuadSortGuard.isShadowBlendProvablyDisabled(true, false, new int[]{0}, false, false));
        assertFalse(ShadowQuadSortGuard.isShadowBlendProvablyDisabled(true, true, new int[0], false, false));
    }

    @Test
    void disablesSkipWhenVoxelizationOrImagesOrConfigOff() {
        assertTrue(ShadowQuadSortGuard.canSkipShadowQuadSort(true, true, false, false, true));
        assertFalse(ShadowQuadSortGuard.canSkipShadowQuadSort(false, true, false, false, true));
        assertFalse(ShadowQuadSortGuard.canSkipShadowQuadSort(true, false, false, false, true));
        assertFalse(ShadowQuadSortGuard.canSkipShadowQuadSort(true, true, true, false, true));
        assertFalse(ShadowQuadSortGuard.canSkipShadowQuadSort(true, true, false, true, true));
        assertFalse(ShadowQuadSortGuard.canSkipShadowQuadSort(true, true, false, false, false));
    }
}
