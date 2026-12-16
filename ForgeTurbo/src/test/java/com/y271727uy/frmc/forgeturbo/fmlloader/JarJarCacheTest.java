package com.y271727uy.frmc.forgeturbo.fmlloader;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class JarJarCacheTest {
    @Test void verifiesForgeAndRejectsUnknownClass() throws Exception {
        try (var input = getClass().getResourceAsStream("/" + JarJarCachePatch.TARGET + ".class");
             var other = getClass().getResourceAsStream("JarJarCache.class")) {
            var patched = JarJarCachePatch.patch(input.readAllBytes());
            assertNotNull(patched);
            var errors = new StringWriter();
            CheckClassAdapter.verify(new ClassReader(patched), false, new PrintWriter(errors));
            assertEquals("", errors.toString());
            assertNull(JarJarCachePatch.patch(other.readAllBytes()));
        }
    }

    @Test void perParentIdentityAndPerSelection() {
        var cache = new JarJarCache((parent, path) -> Optional.of(new Object()));
        var parent = new String("same.jar");
        var path = Path.of("META-INF/jarjar/a.jar");
        var result = cache.apply(parent, path);
        assertSame(result, cache.apply(parent, Path.of(path.toString())));
        assertNotSame(result, cache.apply(new String("same.jar"), path));
        assertNotSame(result, cache.apply(parent, path.resolveSibling("b.jar")));
        String report = "forgeturbo.report.jarJarCache";
        try {
            cache.run();
            assertTrue(System.getProperty(report).contains("reused 1 of 4"));
            assertNotSame(result, cache.apply(parent, path));
        } finally {
            System.clearProperty(report);
        }
    }

    @Test void noNegativeCachingOrExceptionWrapping() {
        var attempts = new AtomicInteger();
        var failure = new IllegalArgumentException();
        var cache = new JarJarCache((parent, path) -> switch (attempts.getAndIncrement()) {
            case 0 -> throw failure;
            case 1 -> Optional.empty();
            default -> Optional.of("ok");
        });
        var path = Path.of("lib.jar");
        assertSame(failure, assertThrows(IllegalArgumentException.class, () -> cache.apply(this, path)));
        assertTrue(cache.apply(this, path).isEmpty());
        assertEquals(Optional.of("ok"), cache.apply(this, path));
        assertEquals(Optional.of("ok"), cache.apply(this, path));
        assertEquals(3, attempts.get());
    }
}
