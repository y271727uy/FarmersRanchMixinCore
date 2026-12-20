package com.y271727uy.frmc.forgeturbo.fmlloader;

import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import cpw.mods.jarhandling.SecureJar;
import net.minecraftforge.fml.loading.moddiscovery.ModAnnotation;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModLanguageProvider;
import net.minecraftforge.forgespi.language.ModFileScanData;
import net.minecraftforge.forgespi.locating.IModFile;
import net.minecraftforge.forgespi.locating.IModProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.annotation.ElementType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ScanCacheTest {
    @TempDir
    Path tmp;

    @AfterEach
    void cleanup() {
        System.getProperties().remove(ScanCache.KEY);
        System.clearProperty("forgeturbo.report.scanCache");
    }

    @Test
    void verifiesPatchedScannerBytecodeAndRejectsUnknownOrDoublePatch() throws Exception {
        try (var input = getClass().getResourceAsStream("/" + ScannerPatch.TARGET + ".class");
             var other = getClass().getResourceAsStream("ScanCache.class")) {
            assertNotNull(input);
            byte[] original = input.readAllBytes();
            byte[] patched = ScannerPatch.patch(original, getClass().getClassLoader());
            assertNotNull(patched);

            StringWriter errors = new StringWriter();
            CheckClassAdapter.verify(new ClassReader(patched), getClass().getClassLoader(), false, new PrintWriter(errors));
            assertEquals("", errors.toString());

            assertNull(ScannerPatch.patch(patched, getClass().getClassLoader()));
            assertNull(ScannerPatch.patch(other.readAllBytes(), getClass().getClassLoader()));
        }
    }

    @Test
    void codecRoundTripsAllSupportedTypesAndRejectsCorruption() throws Throwable {
        ScanDataCodec.Handles handles = ScanDataCodec.Handles.resolve(
                null, ModFileScanData.class, ModAnnotation.class.getClassLoader());

        ModFileScanData src = new ModFileScanData();
        src.getClasses().add(new ModFileScanData.ClassData(
                Type.getObjectType("java/lang/Object"), null, Set.of()));
        src.getClasses().add(new ModFileScanData.ClassData(
                Type.getObjectType("com/example/MyMod"),
                Type.getObjectType("java/lang/Object"),
                Set.of(Type.getObjectType("java/io/Serializable"), Type.getObjectType("java/lang/Runnable"))));

        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("nestedStr", "hello");
        nested.put("nestedEnum", new ModAnnotation.EnumHolder("Lnet/minecraftforge/api/distmarker/Dist;", "CLIENT"));

        Map<String, Object> values = new LinkedHashMap<>();
        values.put("str", "frmc");
        values.put("bool", true);
        values.put("byteVal", (byte) 7);
        values.put("shortVal", (short) 300);
        values.put("charVal", 'Z');
        values.put("intVal", 123456);
        values.put("longVal", 9876543210L);
        values.put("floatVal", 1.5f);
        values.put("doubleVal", 2.75d);
        values.put("typeVal", Type.getObjectType("com/example/Target"));
        values.put("enumVal", new ModAnnotation.EnumHolder("Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber$Bus;", "MOD"));
        values.put("listVal", new ArrayList<>(List.of("a", 42, nested)));
        values.put("mapVal", nested);
        values.put("bytes", new byte[]{1, 2, 3});
        values.put("bools", new boolean[]{true, false});
        values.put("shorts", new short[]{10, 20});
        values.put("chars", new char[]{'a', 'b'});
        values.put("ints", new int[]{100, 200});
        values.put("longs", new long[]{1000L, 2000L});
        values.put("floats", new float[]{0.5f, 1.5f});
        values.put("doubles", new double[]{3.14d, 2.71d});
        values.put("nullVal", null);

        src.getAnnotations().add(new ModFileScanData.AnnotationData(
                Type.getObjectType("net/minecraftforge/fml/common/Mod"),
                ElementType.TYPE,
                Type.getObjectType("com/example/MyMod"),
                "com.example.MyMod",
                values));
        src.getAnnotations().add(new ModFileScanData.AnnotationData(
                Type.getObjectType("net/minecraftforge/eventbus/api/SubscribeEvent"),
                ElementType.METHOD,
                Type.getObjectType("com/example/MyMod"),
                "onInit()V",
                Map.of()));

        byte[] encoded = ScanDataCodec.encode(handles, src);
        assertNotNull(encoded);

        ModFileScanData dst = new ModFileScanData();
        assertTrue(ScanDataCodec.decodeInto(handles, encoded, dst));

        assertEquals(new ArrayList<>(src.getClasses()), new ArrayList<>(dst.getClasses()));
        assertEquals(src.getAnnotations().size(), dst.getAnnotations().size());

        ModFileScanData.AnnotationData decodedFirst = dst.getAnnotations().iterator().next();
        Map<String, Object> dv = decodedFirst.annotationData();
        assertEquals("frmc", dv.get("str"));
        assertEquals(true, dv.get("bool"));
        assertEquals((byte) 7, dv.get("byteVal"));
        assertEquals((short) 300, dv.get("shortVal"));
        assertEquals('Z', dv.get("charVal"));
        assertEquals(123456, dv.get("intVal"));
        assertEquals(9876543210L, dv.get("longVal"));
        assertEquals(1.5f, dv.get("floatVal"));
        assertEquals(2.75d, dv.get("doubleVal"));
        assertEquals(Type.getObjectType("com/example/Target"), dv.get("typeVal"));
        ModAnnotation.EnumHolder eh = assertInstanceOf(ModAnnotation.EnumHolder.class, dv.get("enumVal"));
        assertEquals("Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber$Bus;", eh.getDesc());
        assertEquals("MOD", eh.getValue());
        assertArrayEquals(new byte[]{1, 2, 3}, (byte[]) dv.get("bytes"));
        assertArrayEquals(new boolean[]{true, false}, (boolean[]) dv.get("bools"));
        assertArrayEquals(new short[]{10, 20}, (short[]) dv.get("shorts"));
        assertArrayEquals(new char[]{'a', 'b'}, (char[]) dv.get("chars"));
        assertArrayEquals(new int[]{100, 200}, (int[]) dv.get("ints"));
        assertArrayEquals(new long[]{1000L, 2000L}, (long[]) dv.get("longs"));
        assertArrayEquals(new float[]{0.5f, 1.5f}, (float[]) dv.get("floats"));
        assertArrayEquals(new double[]{3.14d, 2.71d}, (double[]) dv.get("doubles"));
        assertTrue(dv.containsKey("nullVal"));
        assertNull(dv.get("nullVal"));

        byte[] corrupted = Arrays.copyOf(encoded, encoded.length);
        corrupted[encoded.length / 2] ^= 0x5A;
        ModFileScanData clean = new ModFileScanData();
        assertFalse(ScanDataCodec.decodeInto(handles, corrupted, clean));
        assertTrue(clean.getClasses().isEmpty());
        assertTrue(clean.getAnnotations().isEmpty());

        ModFileScanData unsupported = new ModFileScanData();
        unsupported.getAnnotations().add(new ModFileScanData.AnnotationData(
                Type.getObjectType("com/example/Bad"), ElementType.TYPE,
                Type.getObjectType("com/example/Bad"), "com.example.Bad",
                Map.of("bad", new Object())));
        assertNull(ScanDataCodec.encode(handles, unsupported));
    }

    @Test
    void endToEndPatchedScannerHitsCacheSkipsScanFileAndRespectsFilters() throws Exception {
        Path stateDir = tmp.resolve(".forgeturbo");
        Path jarPath = tmp.resolve("sample-mod.jar");
        buildSampleModJar(jarPath, false);

        Class<?> patchedScannerClass = loadPatchedScanner();

        AtomicInteger scanCalls1 = new AtomicInteger();
        AtomicInteger loaderCalls1 = new AtomicInteger();
        ScanCache cache1 = new ScanCache(null, stateDir, false);
        Hooks.register(ScanCache.KEY, cache1);

        ModFileScanData coldResult = runPatchedScanner(patchedScannerClass, jarPath, null, scanCalls1, loaderCalls1);
        cache1.finish();

        assertEquals(1, scanCalls1.get());
        assertEquals(1, loaderCalls1.get());
        assertEquals(0, cache1.hits());
        assertEquals(1, cache1.misses());
        assertEquals(1, cache1.stored());
        assertEquals(2, coldResult.getClasses().size());
        assertTrue(coldResult.getAnnotations().size() >= 2);
        assertTrue(Files.isRegularFile(stateDir.resolve(ScanCache.INDEX_FILE)));

        AtomicInteger scanCalls2 = new AtomicInteger();
        AtomicInteger loaderCalls2 = new AtomicInteger();
        ScanCache cache2 = new ScanCache(null, stateDir, false);
        Hooks.register(ScanCache.KEY, cache2);

        ModFileScanData warmResult = runPatchedScanner(patchedScannerClass, jarPath, null, scanCalls2, loaderCalls2);
        cache2.finish();

        assertEquals(0, scanCalls2.get(), "cached jar must skip ModFile.scanFile");
        assertEquals(1, loaderCalls2.get(), "language provider visitor must still run on cache hit");
        assertEquals(1, cache2.hits());
        assertEquals(0, cache2.misses());
        assertEquals(coldResult.getClasses(), warmResult.getClasses());
        assertEquals(coldResult.getAnnotations().size(), warmResult.getAnnotations().size());

        buildSampleModJar(jarPath, false);
        Files.setLastModifiedTime(jarPath, FileTime.fromMillis(System.currentTimeMillis() + 60_000L));
        AtomicInteger scanCalls3 = new AtomicInteger();
        AtomicInteger loaderCalls3 = new AtomicInteger();
        ScanCache cache3 = new ScanCache(null, stateDir, false);
        Hooks.register(ScanCache.KEY, cache3);

        ModFileScanData rewrittenResult = runPatchedScanner(patchedScannerClass, jarPath, null, scanCalls3, loaderCalls3);
        cache3.finish();

        assertEquals(0, scanCalls3.get());
        assertEquals(1, cache3.hits());
        assertEquals(coldResult.getClasses(), rewrittenResult.getClasses());

        try (Stream<Path> s = Files.list(stateDir.resolve(ScanCache.CACHE_DIR))) {
            Path scFile = s.filter(p -> p.toString().endsWith(".sc")).findFirst().orElseThrow();
            Files.write(scFile, new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11});
        }
        AtomicInteger scanCalls4 = new AtomicInteger();
        AtomicInteger loaderCalls4 = new AtomicInteger();
        ScanCache cache4 = new ScanCache(null, stateDir, false);
        Hooks.register(ScanCache.KEY, cache4);

        ModFileScanData healedResult = runPatchedScanner(patchedScannerClass, jarPath, null, scanCalls4, loaderCalls4);
        cache4.finish();

        assertEquals(1, scanCalls4.get());
        assertEquals(1, cache4.corrupt());
        assertEquals(1, cache4.stored());
        assertEquals(coldResult.getClasses(), healedResult.getClasses());

        buildSampleModJar(jarPath, true);
        Files.setLastModifiedTime(jarPath, FileTime.fromMillis(System.currentTimeMillis() + 120_000L));
        AtomicInteger scanCalls5 = new AtomicInteger();
        AtomicInteger loaderCalls5 = new AtomicInteger();
        ScanCache cache5 = new ScanCache(null, stateDir, false);
        Hooks.register(ScanCache.KEY, cache5);

        ModFileScanData updatedResult = runPatchedScanner(patchedScannerClass, jarPath, null, scanCalls5, loaderCalls5);
        cache5.finish();

        assertEquals(1, scanCalls5.get());
        assertEquals(0, cache5.hits());
        assertEquals(3, updatedResult.getClasses().size());

        AtomicInteger scanCalls6 = new AtomicInteger();
        AtomicInteger loaderCalls6 = new AtomicInteger();
        ScanCache cache6 = new ScanCache(null, stateDir, false);
        Hooks.register(ScanCache.KEY, cache6);

        BiPredicate<String, String> connectorFilter = (path, basePath) -> true;
        runPatchedScanner(patchedScannerClass, jarPath, connectorFilter, scanCalls6, loaderCalls6);
        cache6.finish();

        assertEquals(1, scanCalls6.get());
        assertEquals(1, cache6.skipped());
        assertEquals(0, cache6.hits());

        System.getProperties().remove(ScanCache.KEY);
        AtomicInteger scanCalls7 = new AtomicInteger();
        AtomicInteger loaderCalls7 = new AtomicInteger();
        ModFileScanData noHookResult = runPatchedScanner(patchedScannerClass, jarPath, null, scanCalls7, loaderCalls7);
        assertEquals(1, scanCalls7.get());
        assertEquals(1, loaderCalls7.get());
        assertEquals(3, noHookResult.getClasses().size());
    }

    private static Class<?> loadPatchedScanner() throws Exception {
        byte[] patchedBytes;
        try (var in = ScanCacheTest.class.getResourceAsStream("/" + ScannerPatch.TARGET + ".class")) {
            assertNotNull(in);
            patchedBytes = ScannerPatch.patch(in.readAllBytes(), ScanCacheTest.class.getClassLoader());
            assertNotNull(patchedBytes);
        }
        String binaryName = ScannerPatch.TARGET.replace('/', '.');
        ClassLoader childFirst = new ClassLoader(ScanCacheTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (binaryName.equals(name)) {
                    Class<?> existing = findLoadedClass(name);
                    if (existing != null) {
                        return existing;
                    }
                    Class<?> defined = defineClass(name, patchedBytes, 0, patchedBytes.length);
                    if (resolve) {
                        resolveClass(defined);
                    }
                    return defined;
                }
                return super.loadClass(name, resolve);
            }
        };
        return childFirst.loadClass(binaryName);
    }

    private static ModFileScanData runPatchedScanner(Class<?> scannerClass, Path jarPath,
                                                     BiPredicate<String, String> filter,
                                                     AtomicInteger scanFileCalls,
                                                     AtomicInteger loaderVisitorCalls) throws Exception {
        SecureJar secureJar = filter == null ? SecureJar.from(jarPath) : SecureJar.from(filter, jarPath);
        IModProvider provider = new IModProvider() {
            @Override
            public String name() {
                return "test";
            }

            @Override
            public void scanFile(IModFile file, Consumer<Path> pathConsumer) {
                scanFileCalls.incrementAndGet();
                try (Stream<Path> walk = Files.walk(file.getSecureJar().getRootPath())) {
                    walk.filter(p -> p.toString().endsWith(".class")).forEach(pathConsumer);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }

            @Override
            public void initArguments(Map<String, ?> arguments) {
            }

            @Override
            public boolean isValid(IModFile modFile) {
                return true;
            }
        };

        ModFile modFile = new ModFile(secureJar, provider, f -> null);
        IModLanguageProvider dummyLang = new IModLanguageProvider() {
            @Override
            public String name() {
                return "testlang";
            }

            @Override
            public Consumer<ModFileScanData> getFileVisitor() {
                return scanData -> loaderVisitorCalls.incrementAndGet();
            }

            @Override
            public <R extends net.minecraftforge.forgespi.language.ILifecycleEvent<R>> void consumeLifecycleEvent(
                    java.util.function.Supplier<R> consumeEvent) {
            }
        };
        java.lang.reflect.Field loadersField = ModFile.class.getDeclaredField("loaders");
        loadersField.setAccessible(true);
        loadersField.set(modFile, List.of(dummyLang));

        Constructor<?> ctor = scannerClass.getConstructor(ModFile.class);
        Object scanner = ctor.newInstance(modFile);
        Method scan = scannerClass.getMethod("scan");
        return (ModFileScanData) scan.invoke(scanner);
    }

    private static void buildSampleModJar(Path jarPath, boolean includeThirdClass) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(jarPath))) {
            writeClassEntry(zos, "com/sample/SampleMod.class", makeAnnotatedModClass());
            writeClassEntry(zos, "com/sample/Helper.class", makeSimpleClass("com/sample/Helper", "java/lang/Object"));
            if (includeThirdClass) {
                writeClassEntry(zos, "com/sample/Extra.class", makeSimpleClass("com/sample/Extra", "com/sample/Helper"));
            }
        }
    }

    private static void writeClassEntry(ZipOutputStream zos, String name, byte[] bytes) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(1_700_000_000_000L);
        zos.putNextEntry(entry);
        zos.write(bytes);
        zos.closeEntry();
    }

    private static byte[] makeAnnotatedModClass() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/sample/SampleMod", null,
                "java/lang/Object", new String[]{"java/lang/Runnable"});
        AnnotationVisitor modAnn = cw.visitAnnotation("Lnet/minecraftforge/fml/common/Mod;", true);
        modAnn.visit("value", "samplemod");
        modAnn.visitEnd();

        AnnotationVisitor subAnn = cw.visitAnnotation("Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;", true);
        subAnn.visit("modid", "samplemod");
        subAnn.visitEnum("bus", "Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber$Bus;", "MOD");
        AnnotationVisitor distArr = subAnn.visitArray("value");
        distArr.visitEnum(null, "Lnet/minecraftforge/api/distmarker/Dist;", "CLIENT");
        distArr.visitEnd();
        subAnn.visitEnd();

        FieldVisitor fv = cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "ID", "I", null, 1);
        fv.visitEnd();

        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "onSetup", "()V", null, null);
        mv.visitAnnotation("Lnet/minecraftforge/eventbus/api/SubscribeEvent;", true).visitEnd();
        mv.visitCode();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] makeSimpleClass(String internalName, String superName) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, superName, null);
        cw.visitEnd();
        return cw.toByteArray();
    }
}
