package com.y271727uy.FRMC.integration.embeddium.perf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class QuadSortFastPathTest {
    @Test
    void sortsDescendingStablyAcrossInsertionMergeAndRadixThresholds() {
        Random random = new Random(20261219L);
        for (int n : new int[]{1, 12, 24, 55, 96, 300}) {
            float[] keys = new float[n];
            for (int i = 0; i < n; i++) {
                keys[i] = (i % 7 == 0) ? 5.0f : (random.nextFloat() * 200.0f - 100.0f);
            }
            if (n >= 12) {
                keys[0] = Float.NaN;
                keys[1] = Float.POSITIVE_INFINITY;
                keys[2] = Float.NEGATIVE_INFINITY;
                keys[3] = 0.0f;
                keys[4] = -0.0f;
            }

            Integer[] expected = new Integer[n];
            for (int i = 0; i < n; i++) {
                expected[i] = i;
            }
            Arrays.sort(expected, (a, b) -> Float.compare(keys[b], keys[a]));
            int[] expectedPrim = Arrays.stream(expected).mapToInt(Integer::intValue).toArray();

            int[] actualFull = QuadSortFastPath.sortDescendingStable(keys, n);
            int[] actual = Arrays.copyOf(actualFull, n);
            assertArrayEquals(expectedPrim, actual, "Mismatch for n=" + n);
        }
    }

    @Test
    void extractsFlatCentersAndWritesSortedIndices() {
        int quadCount = 3;
        int stride = 12;
        int vertexBytes = quadCount * 4 * stride;
        int indexBytes = quadCount * 6 * 2;
        ByteBuffer buf = ByteBuffer.allocateDirect(vertexBytes + indexBytes).order(ByteOrder.nativeOrder());

        float[] cx = {1.0f, 5.0f, 3.0f};
        for (int q = 0; q < quadCount; q++) {
            float x = cx[q];
            int base = q * 4 * stride;
            buf.putFloat(base, x - 1.0f);
            buf.putFloat(base + 4, 0.0f);
            buf.putFloat(base + 8, 0.0f);
            buf.putFloat(base + 2 * stride, x + 1.0f);
            buf.putFloat(base + 2 * stride + 4, 0.0f);
            buf.putFloat(base + 2 * stride + 8, 0.0f);
        }

        float[] centers = QuadSortFastPath.extractFlatCenters(buf, 0, stride, quadCount, null);
        assertEquals(1.0f, centers[0], 1e-6f);
        assertEquals(5.0f, centers[3], 1e-6f);
        assertEquals(3.0f, centers[6], 1e-6f);

        QuadSortFastPath.sortAndWriteIndices(
            buf, vertexBytes, VertexFormat.IndexType.SHORT, VertexSorting.DISTANCE_TO_ORIGIN, centers, quadCount
        );

        short[] expectedIndices = {
            4, 5, 6, 6, 7, 4,
            8, 9, 10, 10, 11, 8,
            0, 1, 2, 2, 3, 0
        };
        for (int i = 0; i < expectedIndices.length; i++) {
            assertEquals(expectedIndices[i], buf.getShort(vertexBytes + i * 2));
        }
    }
}
