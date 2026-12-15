package com.y271727uy.frmc.forgeturbo.securejarhandler;

import cpw.mods.jarhandling.SecureJar;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JarPackagesPatchTest {
    /** 真实整合包的 mods 目录；不存在时跳过对应测试。 */
    private static final Path REAL_MODS = Path.of(System.getProperty("forgeturbo.test.mods",
            "D:/Newtrabkl/7-zip/29-jar/Release 2.6.15/.minecraft/versions/机械动力升级测试/mods"));

    @TempDir
    Path tmp;

    @AfterEach
    void clearHook() {
        System.getProperties().remove(FastJarPackages.HOOK_KEY);
    }

    // ---------- 字节码 ----------

    @Test
    void patchesRealSjhJarAndPassesVerification() throws Exception {
        byte[] patched = JarPackagesPatch.patch(originalBytes());
        assertNotNull(patched, "getPackages() and fields should be found in SJH 2.1.10");
        StringWriter errors = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(patched), getClass().getClassLoader(), false, new PrintWriter(errors));
        assertEquals("", errors.toString().trim());
    }

    @Test
    void unknownShapeIsLeftUntouched() throws Exception {
        try (InputStream in = Object.class.getResourceAsStream("Object.class")) {
            assertNull(JarPackagesPatch.patch(in.readAllBytes()));
        }
    }

    // ---------- 快速路径与原实现一致 ----------

    @Test
    void syntheticJarMatchesOriginal() throws Exception {
        Path jar = jar("a.jar", List.of(
                "Root.class", "a/", "a/b/", "a/b/C.class", "a/b/D.class", "a/b/res.txt", "x/y/z/E.class",
                "META-INF/MANIFEST.MF", "META-INF/versions/17/a/b/C.class", "META-INF/foo/Bar.class",
                "only/dirs/", "assets/minecraft/x.png", "odd/name.class.txt"));
        Set<String> fast = FastJarPackages.readPackages(jar);
        assertEquals(Set.of("a.b", "x.y.z"), fast);
        assertEquals(SecureJar.from(jar).getPackages(), fast);
    }

    @Test
    void oddNamesFallBack() throws Exception {
        assertNull(FastJarPackages.readPackages(jar("dot.jar", List.of("./a/B.class"))));
        assertNull(FastJarPackages.readPackages(jar("abs.jar", List.of("/a/B.class"))));
        assertNull(FastJarPackages.readPackages(jar("bs.jar", List.of("a\\B.class"))));
        assertNull(FastJarPackages.readPackages(jar("dd.jar", List.of("a//B.class"))));
        assertNull(FastJarPackages.readPackages(tmp.resolve("missing.jar")));
    }

    @Test
    void hookUsesFastPathOnlyForPlainSingleJar() throws Exception {
        FastJarPackages hook = new FastJarPackages(null);
        Path jar = jar("p.jar", List.of("a/B.class"));
        Object fs = SecureJar.from(jar).getRootPath().getFileSystem();
        assertEquals(Set.of("a"), hook.apply(fs));

        Path dir = Files.createDirectories(tmp.resolve("dir/a"));
        Files.write(dir.resolve("B.class"), new byte[0]);
        assertNull(hook.apply(SecureJar.from(tmp.resolve("dir")).getRootPath().getFileSystem()), "directory");
        assertNull(hook.apply(SecureJar.from(jar, jar("q.jar", List.of("c/D.class"))).getRootPath().getFileSystem()), "two paths");
        // FML 给每个 mod jar 都带 (root, p) -> true：照样走快速路径
        BiPredicate<String, String> fmlFilter = (path, base) -> true;
        assertEquals(Set.of("a"), hook.apply(SecureJar.from(fmlFilter, jar).getRootPath().getFileSystem()));
        assertEquals(2, hook.fast.get());
        assertEquals(2, hook.fallback.get());
    }

    @Test
    void rejectingFilterMatchesSjh() throws Exception {
        Path jar = jar("f.jar", List.of("a/B.class", "a/sub/C.class", "c/X.class", "c/Y.class", "d/e/F.class", "g/H.class"));
        List<String> seenBases = new java.util.ArrayList<>();
        BiPredicate<String, String> filter = (path, base) -> {
            seenBases.add(base);
            return !path.equals("a/") && !path.equals("c/X.class") && !path.equals("d/e/F.class") && !path.equals("g/H.class");
        };
        Set<String> sjh = SecureJar.from(filter, jar).getPackages();
        assertEquals(Set.of("c"), sjh);
        FastJarPackages hook = new FastJarPackages(null);
        assertEquals(sjh, hook.apply(SecureJar.from(filter, jar).getRootPath().getFileSystem()));
        String expectedBase = jar.toString().replace('\\', '/');
        assertTrue(seenBases.stream().allMatch(expectedBase::equals), "base path argument: " + seenBases);
    }

    @Test
    void realModsMatchOriginal() throws Exception {
        Assumptions.assumeTrue(Files.isDirectory(REAL_MODS), "real mods dir not present");
        List<Path> jars;
        try (Stream<Path> files = Files.list(REAL_MODS)) {
            jars = files.filter(p -> p.toString().endsWith(".jar")).sorted().toList();
        }
        List<SecureJar> opened = new java.util.ArrayList<>();
        for (Path jar : jars) {
            opened.add(SecureJar.from((path, base) -> true, jar));
        }
        for (int round = 0; round < 2; round++) {
            FastJarPackages hook = new FastJarPackages(null);
            long slow = 0;
            long quick = 0;
            for (int i = 0; i < jars.size(); i++) {
                SecureJar jar = opened.get(i);
                long t0 = System.nanoTime();
                Set<String> original = originalWalk(jar.getRootPath());
                long t1 = System.nanoTime();
                Object fast = hook.apply(jar.getRootPath().getFileSystem());
                long t2 = System.nanoTime();
                String name = jars.get(i).getFileName().toString();
                assertNotNull(fast, name);
                assertEquals(original, fast, name);
                assertEquals(jar.getPackages(), fast, name);
                slow += t1 - t0;
                quick += t2 - t1;
            }
            System.out.printf("[JarPackagesPatchTest] round %d: %d jars identical; SJH walk %d ms vs zip index %d ms%n",
                    round, jars.size(), slow / 1_000_000, quick / 1_000_000);
        }
    }

    /** SJH 2.1.10 Jar.getPackages() 的原逻辑。 */
    private static Set<String> originalWalk(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            return walk
                    .filter(path -> path.getNameCount() > 0)
                    .filter(path -> !path.getName(0).toString().equals("META-INF"))
                    .filter(path -> path.getFileName().toString().endsWith(".class"))
                    .filter(Files::isRegularFile)
                    .map(Path::getParent)
                    .map(path -> path.toString().replace('/', '.'))
                    .filter(pkg -> pkg.length() != 0)
                    .collect(java.util.stream.Collectors.toSet());
        }
    }

    // ---------- 改写后的真实 Jar 类 ----------

    @Test
    void patchedJarUsesHookAndFallsBackWithout() throws Exception {
        Path jar = jar("r.jar", List.of("a/B.class", "c/d/E.class"));
        Class<?> patchedJar = loadPatchedJar();
        Constructor<?> ctor = patchedJar.getConstructor(java.util.function.Supplier.class, Function.class,
                BiPredicate.class, Path[].class);
        Method getPackages = patchedJar.getMethod("getPackages");

        // 无钩子：原逻辑
        Object plain = ctor.newInstance((java.util.function.Supplier<Manifest>) Manifest::new,
                (Function<Object, Object>) j -> null, null, new Path[]{jar});
        assertEquals(Set.of("a", "c.d"), getPackages.invoke(plain));

        // 有钩子：结果来自钩子，且只调用一次（之后走缓存字段）
        Set<String> marker = Set.of("from.hook");
        int[] calls = {0};
        System.getProperties().put(FastJarPackages.HOOK_KEY, (Function<Object, Object>) fs -> {
            calls[0]++;
            return marker;
        });
        Object hooked = ctor.newInstance((java.util.function.Supplier<Manifest>) Manifest::new,
                (Function<Object, Object>) j -> null, null, new Path[]{jar});
        assertSame(marker, getPackages.invoke(hooked));
        assertSame(marker, getPackages.invoke(hooked));
        assertEquals(1, calls[0]);

        // 钩子返回 null 或类型不对：原逻辑
        System.getProperties().put(FastJarPackages.HOOK_KEY, (Function<Object, Object>) fs -> null);
        Object declined = ctor.newInstance((java.util.function.Supplier<Manifest>) Manifest::new,
                (Function<Object, Object>) j -> null, null, new Path[]{jar});
        assertEquals(Set.of("a", "c.d"), getPackages.invoke(declined));
        System.getProperties().put(FastJarPackages.HOOK_KEY, "not a function");
        Object wrongType = ctor.newInstance((java.util.function.Supplier<Manifest>) Manifest::new,
                (Function<Object, Object>) j -> null, null, new Path[]{jar});
        assertEquals(Set.of("a", "c.d"), getPackages.invoke(wrongType));
    }

    // ---------- 工具 ----------

    /** jarhandling.impl 整包子优先加载（Jar 用改写后的字节，包内互访要同一运行时包），其余 SJH 类仍来自父加载器，UFSP 强转不受影响。 */
    private Class<?> loadPatchedJar() throws Exception {
        URL sjh = SecureJar.class.getProtectionDomain().getCodeSource().getLocation();
        byte[] patched = JarPackagesPatch.patch(originalBytes());
        ClassLoader parent = getClass().getClassLoader();
        URLClassLoader loader = new URLClassLoader(new URL[]{sjh}, parent) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                synchronized (getClassLoadingLock(name)) {
                    if (name.startsWith("cpw.mods.jarhandling.impl.")) {
                        Class<?> c = findLoadedClass(name);
                        if (c == null) {
                            c = name.equals(JarPackagesPatch.TARGET_DOTTED)
                                    ? defineClass(name, patched, 0, patched.length)
                                    : findClass(name);
                        }
                        return c;
                    }
                    return super.loadClass(name, resolve);
                }
            }
        };
        return loader.loadClass(JarPackagesPatch.TARGET_DOTTED);
    }

    private static byte[] originalBytes() throws IOException {
        try (InputStream in = SecureJar.class.getClassLoader().getResourceAsStream(JarPackagesPatch.TARGET + ".class")) {
            assertNotNull(in);
            return in.readAllBytes();
        }
    }

    private Path jar(String name, List<String> entries) throws IOException {
        Map<String, byte[]> map = new LinkedHashMap<>();
        for (String e : entries) {
            map.put(e, e.equals("META-INF/MANIFEST.MF") ? "Manifest-Version: 1.0\n".getBytes() : new byte[0]);
        }
        Path file = tmp.resolve(name);
        try (OutputStream out = Files.newOutputStream(file); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> e : map.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
        return file;
    }
}
