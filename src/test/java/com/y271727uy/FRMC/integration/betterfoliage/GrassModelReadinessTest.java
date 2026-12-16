package com.y271727uy.FRMC.integration.betterfoliage;

import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GrassModelReadinessTest {
    @Test
    void concurrentFirstUsePublishesAllVariantsOnce() throws Exception {
        var guard = new GrassModelReadiness();
        var variants = new Object[16];
        var calls = new AtomicInteger();
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(8);
        try {
            Future<?>[] jobs = new Future<?>[16];
            for (int i = 0; i < jobs.length; i++) {
                int meta = i;
                jobs[i] = pool.submit(() -> {
                    start.await();
                    if (!guard.isReady()) guard.initialize(variants, () -> {
                        calls.incrementAndGet();
                        Arrays.fill(variants, new Object());
                    }, () -> true);
                    assertTrue(guard.usable(variants, meta));
                    return null;
                });
            }
            start.countDown();
            for (var job : jobs) job.get(5, TimeUnit.SECONDS);
            assertEquals(1, calls.get());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void prebuiltModelAndInvalidIndices() {
        var guard = new GrassModelReadiness();
        var variants = new Object[16];
        Arrays.fill(variants, new Object());
        guard.initialize(variants, () -> fail("already baked"), () -> true);
        assertTrue(guard.usable(variants, 0));
        assertFalse(guard.usable(variants, -1));
        assertFalse(guard.usable(variants, 16));
        variants[8] = null;
        assertFalse(guard.usable(variants, 8));
    }

    @Test
    void partialBakeAndMissingTextureUseFallback() {
        var guard = new GrassModelReadiness();
        var variants = new Object[16];
        guard.initialize(variants, () -> variants[0] = new Object(), () -> true);
        assertFalse(guard.usable(variants, 0));
        assertNotNull(guard.failure());
        Arrays.fill(variants, new Object());
        var next = new GrassModelReadiness();
        next.initialize(variants, () -> {}, () -> false);
        assertFalse(next.isReady());
    }

    @Test
    void failedBakeReportsOnceAndNewInstanceCanRecover() {
        var guard = new GrassModelReadiness();
        var variants = new Object[16];
        var failure = new IllegalStateException("atlas unavailable");
        guard.initialize(variants, () -> { throw failure; }, () -> false);
        guard.initialize(variants, () -> fail("no repeated bake"), () -> true);
        assertSame(failure, guard.failure());
        assertTrue(guard.firstFailure());
        assertFalse(guard.firstFailure());
        var next = new GrassModelReadiness();
        next.initialize(variants, () -> Arrays.fill(variants, new Object()), () -> true);
        assertTrue(next.usable(variants, 15));
    }
}
