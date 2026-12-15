package com.y271727uy.frmc.forgeturbo.fmlloader;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModDirDiscovererPatchTest {
    private static final String TARGET_NAME = ModDirDiscovererPatch.TARGET.replace('/', '.');

    @TempDir
    Path tmp;

    @AfterEach
    void clearHook() {
        System.getProperties().remove(ModDirServicePrecheck.HOOK_KEY);
        System.clearProperty("forgeturbo.report.modDirPrecheck");
    }

    // ---------- 字节码 ----------

    @Test
    void patchesRealFmlLoaderClassAndPassesVerification() throws Exception {
        byte[] patched = ModDirDiscovererPatch.patch(originalBytes());
        assertNotNull(patched, "visitFile(Path) should be found in fmlloader 47.4.29");
        StringWriter errors = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(patched), getClass().getClassLoader(), false, new PrintWriter(errors));
        assertEquals("", errors.toString().trim());
    }

    @Test
    void unknownShapeIsLeftUntouched() throws Exception {
        // 任意不含 visitFile(Path) 的类
        byte[] other;
        try (InputStream in = getClass().getResourceAsStream("/java/lang/Object.class")) {
            other = in != null ? in.readAllBytes() : originalBytesOf(String.class);
        }
        assertNull(ModDirDiscovererPatch.patch(other));
    }

    // ---------- 改写后的真实行为 ----------

    @Test
    void withoutHookOriginalLogicStillFindsServiceJar() throws Exception {
        Path serviceJar = jar("svc.jar", Map.of(
                "META-INF/services/net.minecraftforge.forgespi.locating.IModLocator", "x.y.Loc\n",
                "x/y/Loc.class", ""));
        Patched patched = new Patched();
        patched.visitFile(serviceJar);
        assertEquals(1, patched.foundCount());
    }

    @Test
    void hookReturningTrueSkipsTheFile() throws Exception {
        Path serviceJar = jar("svc.jar", Map.of(
                "META-INF/services/net.minecraftforge.forgespi.locating.IModLocator", "x.y.Loc\n",
                "x/y/Loc.class", ""));
        AtomicInteger calls = new AtomicInteger();
        System.getProperties().put(ModDirServicePrecheck.HOOK_KEY, (Predicate<Object>) p -> {
            calls.incrementAndGet();
            return true;
        });
        Patched patched = new Patched();
        patched.visitFile(serviceJar);
        assertEquals(1, calls.get());
        assertEquals(0, patched.foundCount());
    }

    @Test
    void hookReturningFalseRunsOriginalLogic() throws Exception {
        Path serviceJar = jar("svc.jar", Map.of(
                "META-INF/services/net.minecraftforge.forgespi.locating.IModLocator", "x.y.Loc\n",
                "x/y/Loc.class", ""));
        System.getProperties().put(ModDirServicePrecheck.HOOK_KEY, (Predicate<Object>) p -> false);
        Patched patched = new Patched();
        patched.visitFile(serviceJar);
        assertEquals(1, patched.foundCount());
    }

    @Test
    void wrongHookTypeIsIgnored() throws Exception {
        Path serviceJar = jar("svc.jar", Map.of(
                "META-INF/services/net.minecraftforge.forgespi.locating.IModLocator", "x.y.Loc\n",
                "x/y/Loc.class", ""));
        System.getProperties().put(ModDirServicePrecheck.HOOK_KEY, "not a predicate");
        Patched patched = new Patched();
        patched.visitFile(serviceJar);
        assertEquals(1, patched.foundCount());
    }

    @Test
    void precheckAgreesWithOriginalOnAModsDir() throws Exception {
        Path mods = Files.createDirectory(tmp.resolve("mods"));
        Path plain = jarIn(mods, "plain.jar", Map.of("a/b/C.class", ""));
        Path svc = jarIn(mods, "svc.jar", Map.of(
                "META-INF/services/cpw.mods.modlauncher.api.ITransformationService", "x.y.Svc\n",
                "x/y/Svc.class", ""));

        // 原逻辑的结论
        Patched original = new Patched();
        original.visitFile(plain);
        original.visitFile(svc);
        assertEquals(1, original.foundCount());

        // 带钩子：结论一样，而且 plain.jar 被跳过
        ModDirServicePrecheck precheck = new ModDirServicePrecheck();
        System.getProperties().put(ModDirServicePrecheck.HOOK_KEY, precheck);
        Patched withHook = new Patched();
        withHook.visitFile(mods);  // 目录本身：交还原逻辑
        withHook.visitFile(plain);
        withHook.visitFile(svc);
        assertEquals(1, withHook.foundCount());

        // 所有 jar 都访问过：钩子卸下，统计写出
        assertNull(System.getProperties().get(ModDirServicePrecheck.HOOK_KEY));
        String report = System.getProperty("forgeturbo.report.modDirPrecheck");
        assertNotNull(report);
        assertTrue(report.contains("skipped SecureJar.from for 1 of 2 jars"), report);
    }

    // ---------- 预检的保守性 ----------

    @Test
    void precheckIsConservative() throws Exception {
        assertFalse(ModDirServicePrecheck.mayProvideServices(jar("plain.jar", Map.of("a/B.class", ""))));
        assertFalse(ModDirServicePrecheck.mayProvideServices(jar("otherservice.jar", Map.of(
                "META-INF/services/java.sql.Driver", "a.B\n", "a/B.class", ""))));
        for (String service : ModDirServicePrecheck.SERVICES) {
            assertTrue(ModDirServicePrecheck.mayProvideServices(jar("s.jar", Map.of(
                    "META-INF/services/" + service, "a.B\n", "a/B.class", ""))), service);
        }
        assertTrue(ModDirServicePrecheck.mayProvideServices(jar("mi.jar", Map.of("module-info.class", ""))));
        assertTrue(ModDirServicePrecheck.mayProvideServices(jar("mr.jar", Map.of(
                "META-INF/versions/17/module-info.class", ""))));

        Path corrupt = tmp.resolve("corrupt.jar");
        Files.writeString(corrupt, "definitely not a zip");
        assertTrue(ModDirServicePrecheck.mayProvideServices(corrupt));
        Path empty = Files.createFile(tmp.resolve("empty.jar"));
        assertTrue(ModDirServicePrecheck.mayProvideServices(empty));
        assertTrue(ModDirServicePrecheck.mayProvideServices(tmp.resolve("missing.jar")));
    }

    // ---------- helpers ----------

    /** 用子优先的类加载器加载改写后的 ModDirTransformerDiscoverer，其余类走测试类路径。 */
    private final class Patched {
        private final Class<?> type;

        Patched() throws Exception {
            byte[] bytes = ModDirDiscovererPatch.patch(originalBytes());
            ClassLoader parent = ModDirDiscovererPatchTest.class.getClassLoader();
            ClassLoader loader = new ClassLoader("patched", parent) {
                @Override
                protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                    synchronized (getClassLoadingLock(name)) {
                        if (name.equals(TARGET_NAME)) {
                            Class<?> c = findLoadedClass(name);
                            return c != null ? c : defineClass(name, bytes, 0, bytes.length);
                        }
                        return super.loadClass(name, resolve);
                    }
                }
            };
            type = loader.loadClass(TARGET_NAME);
        }

        void visitFile(Path path) throws Exception {
            Method m = type.getDeclaredMethod("visitFile", Path.class);
            m.setAccessible(true);
            m.invoke(null, path);
        }

        int foundCount() throws Exception {
            Field f = type.getDeclaredField("found");
            f.setAccessible(true);
            return ((List<?>) f.get(null)).size();
        }
    }

    private Path jar(String name, Map<String, String> entries) throws IOException {
        Path dir = Files.createTempDirectory(tmp, "jar");
        return jarIn(dir, name, entries);
    }

    private static Path jarIn(Path dir, String name, Map<String, String> entries) throws IOException {
        Path jar = dir.resolve(name);
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (var e : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return jar;
    }

    private static byte[] originalBytes() throws IOException {
        try (InputStream in = ModDirDiscovererPatchTest.class.getClassLoader()
                .getResourceAsStream(ModDirDiscovererPatch.TARGET + ".class")) {
            assertNotNull(in, "fmlloader must be on the test classpath");
            return in.readAllBytes();
        }
    }

    private static byte[] originalBytesOf(Class<?> c) throws IOException {
        try (InputStream in = c.getResourceAsStream(c.getSimpleName() + ".class")) {
            return in.readAllBytes();
        }
    }
}
