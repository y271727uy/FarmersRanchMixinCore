package com.y271727uy.FRMC.integration.touhoulittlemaid;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class AnimationParseCacheTest {
    private final AnimationParseCache<Object> cache = new AnimationParseCache<>();

    private Object parse(byte[] bytes, Function<InputStream, Object> parser) {
        try {
            return cache.parse(new ByteArrayInputStream(bytes), parser);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test void contentAndScope() {
        Object source = new Object();
        int hits = cache.duringReload(() -> {
            assertSame(source, parse(new byte[]{1}, in -> source));
            assertSame(source, parse(new byte[]{1}, in -> fail()));
            assertNotSame(source, parse(new byte[]{2}, in -> new Object()));
            assertEquals(0, cache.duringReload(() ->
                    assertNotSame(source, parse(new byte[]{1}, in -> new Object()))));
            assertSame(source, parse(new byte[]{1}, in -> fail()));
        });
        assertEquals(2, hits);
        assertNotSame(source, parse(new byte[]{1}, in -> new Object()));
    }

    @Test void failedReloadDoesNotLeak() {
        assertThrows(IllegalArgumentException.class, () -> cache.duringReload(() -> {
            parse(new byte[]{1}, in -> new Object());
            throw new IllegalArgumentException();
        }));
        assertEquals("fresh", parse(new byte[]{1}, in -> "fresh"));
    }

    @Test void largeInputReplayedInFullWithoutCaching() {
        byte[] data = new byte[1024 * 1024 + 32];
        data[data.length - 1] = 42;
        assertEquals(0, cache.duringReload(() -> {
            for (int i = 0; i < 2; i++) {
                assertArrayEquals(data, (byte[]) parse(data, in -> {
                    try {
                        return in.readAllBytes();
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }));
            }
        }));
    }
}
