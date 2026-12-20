package com.y271727uy.FRMC.integration.oculus.perf;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.util.CubicSampler;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class FastBiomeColorSamplerTest {
    @Test
    void matchesVanillaGaussianSampleForHeterogeneousBiomes() {
        Vec3 pos = new Vec3(12.35D, 64.75D, -8.2D);
        FastBiomeColorSampler.IntColorFetcher fetcher = (x, y, z) -> ((x * 37 + y * 13 + z * 19) & 0xFFFFFF);

        Vec3 expected = CubicSampler.gaussianSampleVec3(pos, (x, y, z) -> Vec3.fromRGB24(fetcher.fetch(x, y, z)));
        Vec3 actual = FastBiomeColorSampler.sampleRgb24(pos, fetcher);

        assertEquals(expected.x, actual.x, 1e-12D);
        assertEquals(expected.y, actual.y, 1e-12D);
        assertEquals(expected.z, actual.z, 1e-12D);
    }

    @Test
    void shortCircuitsTransformerOnceForHomogeneousBiomes() {
        Vec3 pos = new Vec3(3.1D, 10.4D, 5.9D);
        int rgb = 0x78A7FF;
        AtomicInteger calls = new AtomicInteger();

        Vec3 actual = FastBiomeColorSampler.sampleRgb24Transformed(
            pos,
            (x, y, z) -> rgb,
            color -> {
                calls.incrementAndGet();
                return color.scale(0.5D);
            }
        );

        assertEquals(1, calls.get());
        Vec3 expected = Vec3.fromRGB24(rgb).scale(0.5D);
        assertEquals(expected.x, actual.x, 1e-12D);
        assertEquals(expected.y, actual.y, 1e-12D);
        assertEquals(expected.z, actual.z, 1e-12D);
    }

    @Test
    void matchesVanillaGaussianSampleWithTransformForMixedBiomes() {
        Vec3 pos = new Vec3(-4.6D, 20.15D, 9.85D);
        FastBiomeColorSampler.IntColorFetcher fetcher = (x, y, z) -> (x >= -4) ? 0xAABBCC : 0x334455;
        FastBiomeColorSampler.ColorTransformer transformer = color -> new Vec3(color.x * 0.8D, color.y * 0.9D, color.z * 0.7D);

        Vec3 expected = CubicSampler.gaussianSampleVec3(
            pos,
            (x, y, z) -> transformer.apply(Vec3.fromRGB24(fetcher.fetch(x, y, z)))
        );
        Vec3 actual = FastBiomeColorSampler.sampleRgb24Transformed(pos, fetcher, transformer);

        assertEquals(expected.x, actual.x, 1e-12D);
        assertEquals(expected.y, actual.y, 1e-12D);
        assertEquals(expected.z, actual.z, 1e-12D);
    }
}
