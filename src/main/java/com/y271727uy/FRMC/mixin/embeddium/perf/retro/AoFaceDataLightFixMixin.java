package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "me.jellysquid.mods.sodium.client.model.light.smooth.AoFaceData", remap = false)
public abstract class AoFaceDataLightFixMixin {
    @ModifyReturnValue(method = "calculateCornerBrightness(IIIIZZZZ)I", at = @At("RETURN"), require = 0)
    private static int frmc$separateSkyAndBlockLightAverage(
        int original,
        int a, int b, int c, int d,
        boolean aEmissive, boolean bEmissive, boolean cEmissive, boolean dEmissive
    ) {
        if (!EmbeddiumPortConfig.lightSourceAoFix()) {
            return original;
        }

        int aBl = aEmissive ? 0xF0 : (a & 0xFF);
        int bBl = bEmissive ? 0xF0 : (b & 0xFF);
        int cBl = cEmissive ? 0xF0 : (c & 0xFF);
        int dBl = dEmissive ? 0xF0 : (d & 0xFF);

        int aSl = aEmissive ? 0xF0 : ((a >>> 16) & 0xFF);
        int bSl = bEmissive ? 0xF0 : ((b >>> 16) & 0xFF);
        int cSl = cEmissive ? 0xF0 : ((c >>> 16) & 0xFF);
        int dSl = dEmissive ? 0xF0 : ((d >>> 16) & 0xFF);

        int bl = frmc$blendChannel(aBl, bBl, cBl, dBl);
        int sl = frmc$blendChannel(aSl, bSl, cSl, dSl);
        return (sl << 16) | bl;
    }

    @Unique
    private static int frmc$blendChannel(int a, int b, int c, int d) {
        if (a == 0 || b == 0 || c == 0 || d == 0) {
            int min = frmc$minNonZero(
                frmc$minNonZero(a, b),
                frmc$minNonZero(c, d)
            );
            a = Math.max(a, min);
            b = Math.max(b, min);
            c = Math.max(c, min);
            d = Math.max(d, min);
        }
        return ((a + b + c + d) >> 2) & 0xFF;
    }

    @Unique
    private static int frmc$minNonZero(int a, int b) {
        if (a == 0) {
            return b;
        }
        if (b == 0) {
            return a;
        }
        return Math.min(a, b);
    }
}
