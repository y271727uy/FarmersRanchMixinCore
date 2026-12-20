package com.y271727uy.FRMC.integration.oculus.perf;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShadowEntityCullerTest {
    @Test
    void cullsDistantSmallEntityBelowMinTexelsInOrthogonalPass() {
        assertTrue(ShadowEntityCuller.shouldCullByTexelFootprint(0.4D, 20.0D * 20.0D, 16, 2, 128.0F, 1024, true));
        assertFalse(ShadowEntityCuller.shouldCullByTexelFootprint(0.6D, 20.0D * 20.0D, 16, 2, 128.0F, 1024, true));
    }

    @Test
    void protectsCloseLargeAndNonOrthogonalEntities() {
        assertFalse(ShadowEntityCuller.shouldCullByTexelFootprint(0.3D, 16.0D * 16.0D, 16, 2, 128.0F, 1024, true));
        assertFalse(ShadowEntityCuller.shouldCullByTexelFootprint(2.0D, 100.0D * 100.0D, 16, 8, 256.0F, 512, true));
        assertFalse(ShadowEntityCuller.shouldCullByTexelFootprint(0.3D, 50.0D * 50.0D, 16, 2, 128.0F, 1024, false));
        assertFalse(ShadowEntityCuller.shouldCullByTexelFootprint(0.3D, 50.0D * 50.0D, 16, 0, 128.0F, 1024, true));
    }

    @Test
    void zeroSkyLightBoxRequiresAllSamplePointsToBeDark() {
        assertTrue(ShadowEntityCuller.isZeroSkyLightBox((x, y, z) -> 0, 0.2D, 64.0D, 0.2D, 0.8D, 65.8D, 0.8D));
        assertFalse(ShadowEntityCuller.isZeroSkyLightBox(
            (x, y, z) -> (x == 1 && y == 65 && z == 1) ? 1 : 0,
            0.2D, 64.0D, 0.2D, 1.4D, 65.8D, 1.4D
        ));
    }
}
