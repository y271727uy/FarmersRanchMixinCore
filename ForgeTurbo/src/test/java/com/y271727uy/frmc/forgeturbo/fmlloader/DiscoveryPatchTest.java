package com.y271727uy.frmc.forgeturbo.fmlloader;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class DiscoveryPatchTest {
    private static byte[] bytes(String name) throws IOException {
        try (var in = DiscoveryPatchTest.class.getResourceAsStream("/" + name + ".class")) {
            return in.readAllBytes();
        }
    }

    @Test void verifyActualClasses() throws Exception {
        var locator = bytes(DiscoveryPatch.LOCATOR);
        var provider = bytes(DiscoveryPatch.PROVIDER);
        assertNull(DiscoveryPatch.patchLocator(provider));
        assertNull(DiscoveryPatch.guardProvider(locator));
        for (var patched : List.of(DiscoveryPatch.patchLocator(locator), DiscoveryPatch.guardProvider(provider))) {
            var errors = new StringWriter();
            CheckClassAdapter.verify(new ClassReader(patched), false, new PrintWriter(errors));
            assertEquals("", errors.toString());
        }
    }

    @Test void orderedAndUnmodifiable() {
        var second = new CountDownLatch(1);
        var result = ParallelDiscovery.scan(List.of(1, 2, 3, 4, 5), n -> {
            if (n == 2) second.countDown();
            if (n == 1) await(second);
            return n * 3;
        }, 2);
        assertEquals(List.of(3, 6, 9, 12, 15), result);
        assertThrows(UnsupportedOperationException.class, () -> result.add(0));
    }

    @Test void propagatesFirstFailureInCandidateOrderAndClosesStream() {
        var first = new IllegalArgumentException("first");
        var second = new CountDownLatch(1);
        var closed = new AtomicBoolean();
        var hook = new ParallelDiscovery(2);
        var stream = Stream.<Object>of(1, 2).onClose(() -> closed.set(true));
        var failure = assertThrows(IllegalArgumentException.class, () -> hook.apply(stream, n -> {
            if (n.equals(1)) {
                await(second);
                throw first;
            }
            second.countDown();
            throw new IllegalStateException("second");
        }));
        assertSame(first, failure);
        assertTrue(closed.get());
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException ex) {
            throw new AssertionError(ex);
        }
    }
}
