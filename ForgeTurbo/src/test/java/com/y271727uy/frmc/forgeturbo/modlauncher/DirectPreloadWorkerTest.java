package com.y271727uy.frmc.forgeturbo.modlauncher;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

import java.security.ProtectionDomain;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class DirectPreloadWorkerTest {

    private static byte[] buildSimpleClass(String internalName, String superInternal, String[] ifaces) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, superInternal, ifaces);
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] buildInterface(String internalName) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT,
                internalName, null, "java/lang/Object", null);
        cw.visitEnd();
        return cw.toByteArray();
    }

    static final class TestDirectLoader extends ClassLoader {
        static {
            registerAsParallelCapable();
        }

        TestDirectLoader() {
            super(TestDirectLoader.class.getClassLoader());
        }

        Class<?> loaded(String name) {
            return findLoadedClass(name);
        }

        Object lockFor(String name) {
            return getClassLoadingLock(name);
        }

        Class<?> defineRaw(String name, byte[] bytes, ProtectionDomain pd) {
            return defineClass(name, bytes, 0, bytes.length, pd);
        }
    }

    static final class StubBackend implements DirectPreloadWorker.Backend {
        final TestDirectLoader loader = new TestDirectLoader();
        final Map<String, byte[]> classBytes = new HashMap<>();
        final Set<String> mixinExcluded = new HashSet<>();
        final Set<String> invalidClasses = new HashSet<>();
        final Set<String> loadedTracker = ConcurrentHashMap.newKeySet();
        final Set<String> definedPackages = ConcurrentHashMap.newKeySet();
        final AtomicBoolean moduleGateReady = new AtomicBoolean(true);
        final AtomicBoolean stateChanged = new AtomicBoolean(false);
        final Class<?> eventBase;
        final ProtectionDomain sharedPd = DirectPreloadWorkerTest.class.getProtectionDomain();

        StubBackend(Class<?> eventBase) {
            this.eventBase = eventBase;
        }

        StubBackend(TestDirectLoader loader, Class<?> eventBase) {
            this.eventBase = eventBase;
            this.customLoader = loader;
        }

        private TestDirectLoader customLoader;

        TestDirectLoader activeLoader() {
            return customLoader != null ? customLoader : loader;
        }

        @Override
        public Class<?> findLoaded(String binaryName) {
            return activeLoader().loaded(binaryName);
        }

        @Override
        public Object loadingLock(String binaryName) {
            return activeLoader().lockFor(binaryName);
        }

        @Override
        public int admitName(String binaryName) {
            if (mixinExcluded.contains(binaryName)) {
                return DirectPreloadWorker.SKIP_MIXIN;
            }
            if (invalidClasses.contains(binaryName)) {
                return DirectPreloadWorker.SKIP_INVALID;
            }
            return classBytes.containsKey(binaryName)
                    ? DirectPreloadWorker.ADMIT_OK
                    : DirectPreloadWorker.SKIP_NOT_IN_LOADER;
        }

        @Override
        public byte[] readRawBytes(String binaryName) {
            return classBytes.get(binaryName);
        }

        @Override
        public String[] mixinTargetArray() {
            return new String[0];
        }

        @Override
        public void mergeNestHosts(Set<String> extraNestHosts) {
        }

        @Override
        public int maxClassMajor() {
            return ClassFileInspector.currentJvmMaxMajor();
        }

        @Override
        public boolean previewEnabled() {
            return false;
        }

        @Override
        public String oppositeDist() {
            return "DEDICATED_SERVER";
        }

        @Override
        public boolean asmParses(byte[] bytes) {
            try {
                new ClassReader(bytes).accept(new ClassNode(Opcodes.ASM9), ClassReader.EXPAND_FRAMES);
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        @Override
        public boolean verifyUnsignedEntry(String binaryName, byte[] bytes) {
            return true;
        }

        @Override
        public boolean parentAlreadyLoaded(String binaryName) {
            return false;
        }

        @Override
        public void initiateFromParent(String binaryName) throws Throwable {
            Class.forName(binaryName, false, activeLoader());
        }

        @Override
        public boolean isEventSubclass(Class<?> superClass) {
            return eventBase != null && eventBase.isAssignableFrom(superClass);
        }

        @Override
        public String pendingModuleGate(String binaryName) {
            return moduleGateReady.get() ? null : "testmod";
        }

        @Override
        public boolean isModuleGateReady(String moduleName) {
            return moduleGateReady.get();
        }

        @Override
        public void ensurePackageDefined(String binaryName) {
            String pkg = ModLauncherBridge.packageOf(binaryName);
            if (pkg != null) {
                definedPackages.add(pkg);
            }
        }

        @Override
        public boolean isInvalidClass(String binaryName) {
            return invalidClasses.contains(binaryName);
        }

        @Override
        public boolean stateChanged() {
            return stateChanged.get();
        }

        @Override
        public boolean recordTrackerBeforeDefine(String binaryName) {
            if (invalidClasses.contains(binaryName)) {
                return false;
            }
            loadedTracker.add(binaryName);
            return true;
        }

        @Override
        public Class<?> defineDirect(String binaryName, byte[] bytes) {
            return activeLoader().defineRaw(binaryName, bytes, sharedPd);
        }
    }

    @Test
    void definesSupertypesFirstAndUpdatesTrackerAndPackage() throws Exception {
        StubBackend backend = new StubBackend(null);
        String iface = "test.direct.MyIface";
        String base = "test.direct.MyBase";
        String child = "test.direct.MyChild";
        backend.classBytes.put(iface, buildInterface("test/direct/MyIface"));
        backend.classBytes.put(base, buildSimpleClass("test/direct/MyBase", "java/lang/Object", null));
        backend.classBytes.put(child, buildSimpleClass("test/direct/MyChild", "test/direct/MyBase", new String[]{"test/direct/MyIface"}));

        DirectPreloadWorker worker = new DirectPreloadWorker(backend, new String[]{child}, 1,
                System.nanoTime() + TimeUnit.SECONDS.toNanos(10));
        worker.start();
        assertTrue(worker.awaitFinished(5000));

        assertEquals(DirectPreloadWorker.STOP_LIST_DONE, worker.stopReasonCode());
        assertEquals(3, worker.defined.get());
        assertEquals(2, worker.superFirst.get());
        assertEquals(0, worker.errors.get());
        assertNotNull(backend.loader.loaded(iface));
        assertNotNull(backend.loader.loaded(base));
        assertNotNull(backend.loader.loaded(child));
        assertTrue(backend.loadedTracker.containsAll(Set.of(iface, base, child)));
        assertTrue(backend.definedPackages.contains("test.direct"));
    }

    @Test
    void defersOnMixinSupertypeAndModuleWitnessGateUntilOpened() throws Exception {
        StubBackend backend = new StubBackend(null);
        String mixinBase = "test.defer.MixinBase";
        String sub = "test.defer.SubOfMixin";
        byte[] baseBytes = buildSimpleClass("test/defer/MixinBase", "java/lang/Object", null);
        backend.classBytes.put(mixinBase, baseBytes);
        backend.classBytes.put(sub, buildSimpleClass("test/defer/SubOfMixin", "test/defer/MixinBase", null));
        backend.mixinExcluded.add(mixinBase);
        backend.moduleGateReady.set(false);

        DirectPreloadWorker worker = new DirectPreloadWorker(backend, new String[]{sub}, 1,
                System.nanoTime() + TimeUnit.SECONDS.toNanos(10));
        worker.start();

        long waitEnd = System.currentTimeMillis() + 2000;
        while (worker.deferred.get() == 0 && System.currentTimeMillis() < waitEnd) {
            Thread.sleep(10);
        }
        assertNull(backend.loader.loaded(sub));
        assertTrue(worker.deferred.get() >= 1);

        backend.loader.defineRaw(mixinBase, baseBytes, backend.sharedPd);
        Thread.sleep(60);
        assertNull(backend.loader.loaded(sub));

        backend.moduleGateReady.set(true);
        assertTrue(worker.awaitFinished(5000));
        assertNotNull(backend.loader.loaded(sub));
        assertEquals(1, worker.defined.get());
        assertTrue(worker.released.get() >= 2);
    }

    @Test
    void skipsEventSubclassesAndStopsImmediatelyOnStateChange() throws Exception {
        TestDirectLoader sharedLoader = new TestDirectLoader();
        byte[] evBytes = buildSimpleClass("test/ev/FakeEvent", "java/lang/Object", null);
        Class<?> loadedEvent = sharedLoader.defineRaw("test.ev.FakeEvent", evBytes, DirectPreloadWorkerTest.class.getProtectionDomain());

        StubBackend real = new StubBackend(sharedLoader, loadedEvent);
        real.classBytes.put("test.ev.SubEvent", buildSimpleClass("test/ev/SubEvent", "test/ev/FakeEvent", null));
        real.classBytes.put("test.ev.Normal", buildSimpleClass("test/ev/Normal", "java/lang/Object", null));

        DirectPreloadWorker worker = new DirectPreloadWorker(real,
                new String[]{"test.ev.SubEvent", "test.ev.Normal"}, 1,
                System.nanoTime() + TimeUnit.SECONDS.toNanos(10));
        worker.start();
        assertTrue(worker.awaitFinished(5000));
        assertNull(sharedLoader.loaded("test.ev.SubEvent"));
        assertNotNull(sharedLoader.loaded("test.ev.Normal"));
        assertEquals(1, worker.defined.get());
        assertEquals(1, worker.skipped.get());

        StubBackend drift = new StubBackend(null);
        drift.classBytes.put("test.drift.A", buildSimpleClass("test/drift/A", "java/lang/Object", null));
        drift.stateChanged.set(true);
        DirectPreloadWorker driftWorker = new DirectPreloadWorker(drift, new String[]{"test.drift.A"}, 1,
                System.nanoTime() + TimeUnit.SECONDS.toNanos(10));
        driftWorker.start();
        assertTrue(driftWorker.awaitFinished(5000));
        assertEquals(DirectPreloadWorker.STOP_STATE_CHANGED, driftWorker.stopReasonCode());
        assertNull(drift.loader.loaded("test.drift.A"));
    }

    @Test
    void classPreloadDirectModeFailsClosedGracefullyWhenBridgeRefuses(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) throws Exception {
        TestDirectLoader loader = new TestDirectLoader();
        ClassPreload preload = new ClassPreload(tmp.resolve("preload-classes.txt"), "fp1",
                java.util.List.of("com.example.A"), "list ok", 1,
                loader.getClass().getName(), Thread.currentThread().getName()).direct(true);
        preload.readyCheck = l -> true;
        preload.directBackendFactory = (inst, cl, plan) -> ModLauncherBridge.BindOutcome.refuse("simulated unknown plugin");

        preload.transform(loader, "com/example/Trigger", null, null, new byte[0]);
        assertTrue(preload.awaitPreload(2000));
        assertTrue(preload.stopReason().contains("simulated unknown plugin"), preload.stopReason());
        assertEquals(0, preload.preloadedCount());
        assertFalse(java.nio.file.Files.exists(tmp.resolve(PreloadState.RUNNING_MARKER)));
    }

    @Test
    void syntheticNameFilterCoversMixinExtrasAndHexSuffix() {
        assertTrue(DirectPreloadWorker.isSyntheticClassName("com.llamalad7.mixinextras.wrapper.generated.Foo"));
        assertTrue(DirectPreloadWorker.isSyntheticClassName("net.minecraft.Foo$Anonymous$1"));
        assertTrue(DirectPreloadWorker.isSyntheticClassName("net.minecraft.Foo$0123456789abcdef0123456789abcdef"));
        assertTrue(DirectPreloadWorker.isSyntheticClassName("com.example.__Wrapper_Event"));
        assertFalse(DirectPreloadWorker.isSyntheticClassName("net.minecraft.world.item.Item"));
        assertFalse(DirectPreloadWorker.isSyntheticClassName("net.minecraft.Foo$Inner"));
    }

    enum DummyPhase { BEFORE, AFTER }

    static final class PurePlugin {
        private final Set<String> targets = Set.of("com.example.Target");

        public EnumSet<DummyPhase> handlesClass(Type classType, boolean isEmpty) {
            if (!isEmpty && targets.contains(classType.getClassName())) {
                return EnumSet.of(DummyPhase.BEFORE);
            }
            return EnumSet.noneOf(DummyPhase.class);
        }
    }

    static final class ImpurePlugin {
        private int counter;

        public EnumSet<DummyPhase> handlesClass(Type classType, boolean isEmpty) {
            counter++;
            return EnumSet.noneOf(DummyPhase.class);
        }
    }

    @Test
    void pureHandlesClassAuditorDistinguishesPureAndStatefulPlugins() {
        assertNull(ModLauncherBridge.verifyPureHandlesClass(PurePlugin.class));
        assertNotNull(ModLauncherBridge.verifyPureHandlesClass(ImpurePlugin.class));
    }
}
