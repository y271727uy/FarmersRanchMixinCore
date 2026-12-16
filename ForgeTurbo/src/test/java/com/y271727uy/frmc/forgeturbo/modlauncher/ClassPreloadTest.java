package com.y271727uy.frmc.forgeturbo.modlauncher;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassPreloadTest {
    private static final String FIXTURE = "com.y271727uy.frmc.forgeturbo.modlauncher.fixture.Fixture";

    @TempDir
    Path tmp;

    @AfterEach
    void cleanup() {
        main.shutdownNow();
        System.getProperties().remove(ClassPreload.STOP_HOOK_KEY);
        System.clearProperty("forgeturbo.test.fixtureInitFails");
    }

    /** 子优先加载 fixture 包，模拟游戏类加载器；可指定某个类加载时抛出非“类不存在”的错误。 */
    static final class GameLoader extends ClassLoader {
        final String failing;

        GameLoader(String failing) {
            super(GameLoader.class.getClassLoader());
            this.failing = failing;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                if (!name.startsWith(FIXTURE)) {
                    return super.loadClass(name, resolve);
                }
                Class<?> c = findLoadedClass(name);
                if (c != null) {
                    return c;
                }
                if (name.equals(failing)) {
                    throw new IllegalStateException("simulated mixin apply error");
                }
                try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                    if (in == null) {
                        throw new ClassNotFoundException(name);
                    }
                    byte[] bytes = in.readAllBytes();
                    return defineClass(name, bytes, 0, bytes.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        }

        boolean isLoaded(String name) {
            return findLoadedClass(name) != null;
        }
    }

    private ClassPreload preload(List<String> planned) {
        ClassPreload p = new ClassPreload(tmp.resolve(".forgeturbo").resolve("preload-classes.txt"), "fp", planned,
                planned == null ? "recording" : "list ok", 2, GameLoader.class.getName(), "main");
        p.readyCheck = l -> true;
        return p;
    }

    /** 模拟“正在变换另一个类”时的嵌套类定义。 */
    static final class FakeTransformer {
        static void transformNested(ClassPreload p, ClassLoader loader, String name) {
            p.transform(loader, name, null, null, new byte[0]);
        }
    }

    /** 整个测试共用一个名为 main 的线程（预加载绑定第一个 main 线程对象，和游戏里一样）。 */
    private final java.util.concurrent.ExecutorService main =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> new Thread(r, "main"));

    private void onMain(Runnable r) throws Exception {
        main.submit(r).get();
    }

    private void defineOnMain(ClassPreload p, ClassLoader loader, String... internalNames) throws Exception {
        onMain(() -> {
            for (String n : internalNames) {
                p.transform(loader, n, null, null, new byte[0]);
            }
        });
    }

    @Test
    void recordsMainThreadGameClassesAndWritesList() throws Exception {
        ClassPreload p = preload(null);
        GameLoader loader = new GameLoader(null);
        // 不是游戏加载器、不是 main 线程：忽略
        p.transform(getClass().getClassLoader(), "x/Ignored", null, null, new byte[0]);
        defineOnMain(p, loader, "a/First", "a/Foo$$Lambda/0x1234", "a/__Foo_handle_Event", "org/spongepowered/asm/synthetic/args/Args$1", "b/Second");
        defineOnMain(p, new ClassLoader() { }, "c/OtherLoader");
        String report = p.finish("test");
        assertTrue(report.contains("wrote 2 classes"), report);
        List<String> lines = Files.readAllLines(tmp.resolve(".forgeturbo").resolve("preload-classes.txt"), StandardCharsets.UTF_8);
        assertEquals(List.of(ClassPreload.HEADER, ClassPreload.FINGERPRINT + "fp", "a.First", "b.Second"), lines);
        // 再次调用不重写
        assertFalse(p.finish("again").contains("wrote"));
    }

    @Test
    void preloadsListedClassesWithoutInitialising() throws Exception {
        System.setProperty("forgeturbo.test.fixtureInitFails", "true");
        List<String> planned = List.of(FIXTURE + "A", "does.not.Exist", FIXTURE + "B", FIXTURE + "C");
        ClassPreload p = preload(planned);
        GameLoader loader = new GameLoader(null);
        defineOnMain(p, loader, "some/FirstGameClass");
        assertTrue(p.awaitPreload(10_000));
        assertEquals(3, p.preloadedCount());
        assertEquals(1, p.missingCount());
        assertEquals("list done", p.stopReason());
        for (String n : List.of("A", "B", "C")) {
            assertTrue(loader.isLoaded(FIXTURE + n));
        }
        // 预加载模式不写列表
        assertFalse(p.finish("test").contains("wrote"));
        assertFalse(Files.exists(tmp.resolve(".forgeturbo").resolve("preload-classes.txt")));
    }

    @Test
    void stopsOnUnexpectedLoadError() throws Exception {
        List<String> planned = List.of(FIXTURE + "A", FIXTURE + "B", FIXTURE + "C");
        ClassPreload p = new ClassPreload(tmp.resolve("list.txt"), "fp", planned, "list ok", 1, GameLoader.class.getName(), "main");
        p.readyCheck = l -> true;
        GameLoader loader = new GameLoader(FIXTURE + "B");
        defineOnMain(p, loader, "some/FirstGameClass");
        assertTrue(p.awaitPreload(10_000));
        assertTrue(p.stopReason().startsWith("error preloading " + FIXTURE + "B"), p.stopReason());
        assertTrue(loader.isLoaded(FIXTURE + "A"));
        assertFalse(loader.isLoaded(FIXTURE + "C"));
    }

    @Test
    void skipsClassesLoadedInsideAnotherTransform() throws Exception {
        ClassPreload p = preload(null);
        p.transformerFrame = FakeTransformer.class.getName();
        GameLoader loader = new GameLoader(null);
        onMain(() -> {
            p.transform(loader, "a/Outer", null, null, new byte[0]);
            FakeTransformer.transformNested(p, loader, "a/LoadedByMixinPlugin");
            p.transform(loader, "a/After", null, null, new byte[0]);
        });
        String report = p.finish("test");
        assertTrue(report.contains("skipped 1 nested"), report);
        List<String> lines = Files.readAllLines(tmp.resolve(".forgeturbo").resolve("preload-classes.txt"), StandardCharsets.UTF_8);
        assertEquals(List.of("a.Outer", "a.After"), lines.subList(2, lines.size()));
    }

    @Test
    void waitsUntilMixinSelectedAndOutsideTransforms() throws Exception {
        ClassPreload p = preload(List.of(FIXTURE + "A"));
        p.transformerFrame = FakeTransformer.class.getName();
        java.util.concurrent.atomic.AtomicBoolean ready = new java.util.concurrent.atomic.AtomicBoolean();
        p.readyCheck = l -> ready.get();
        GameLoader loader = new GameLoader(null);
        defineOnMain(p, loader, "some/Early1", "some/Early2");
        assertFalse(p.awaitPreload(200));
        ready.set(true);
        onMain(() -> FakeTransformer.transformNested(p, loader, "some/Nested"));
        assertFalse(loader.isLoaded(FIXTURE + "A"));
        defineOnMain(p, loader, "some/Later");
        assertTrue(p.awaitPreload(10_000));
        assertTrue(loader.isLoaded(FIXTURE + "A"));
        assertTrue(p.finish("test").contains("preloaded 1"));
    }

    @Test
    void filtersAndErrorClassification() {
        assertTrue(ClassPreload.keep("net/minecraft/client/Minecraft"));
        assertFalse(ClassPreload.keep("net/minecraft/Foo$$Lambda"));
        assertFalse(ClassPreload.keep("net/minecraft/Foo/0x0000"));
        assertFalse(ClassPreload.keep("com/example/__Listener_onEvent_TickEvent"));
        assertFalse(ClassPreload.keep("org/spongepowered/asm/synthetic/args/Args$7"));
        assertTrue(ClassPreload.onlyMissing(new ClassNotFoundException("x")));
        assertTrue(ClassPreload.onlyMissing(new NoClassDefFoundError("x")));
        assertTrue(ClassPreload.onlyMissing(new ClassNotFoundException("x", new NoClassDefFoundError("y"))));
        assertFalse(ClassPreload.onlyMissing(new ClassNotFoundException("x", new IllegalStateException("mixin"))));
        assertFalse(ClassPreload.onlyMissing(new IllegalStateException("x")));
    }

    @Test
    void fingerprintTracksModsFolder() throws Exception {
        Path mods = Files.createDirectories(tmp.resolve("mods"));
        String empty = ClassPreload.fingerprint(mods);
        Files.write(mods.resolve("a.jar"), new byte[]{1, 2, 3});
        String one = ClassPreload.fingerprint(mods);
        assertNotNull(one);
        assertFalse(empty.equals(one));
        assertEquals(one, ClassPreload.fingerprint(mods));
        Files.write(mods.resolve("readme.txt"), new byte[]{1});
        assertEquals(one, ClassPreload.fingerprint(mods));
        Files.write(mods.resolve("a.jar"), new byte[]{1, 2, 3, 4});
        assertFalse(one.equals(ClassPreload.fingerprint(mods)));
        assertNull(System.getProperties().get(ClassPreload.STOP_HOOK_KEY));
    }
}
