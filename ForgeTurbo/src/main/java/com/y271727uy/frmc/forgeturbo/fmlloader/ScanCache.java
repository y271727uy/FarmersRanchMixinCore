package com.y271727uy.frmc.forgeturbo.fmlloader;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import com.y271727uy.frmc.forgeturbo.hook.ModuleAccess;

import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ScanCache implements Function<Object[], Object>, Runnable {
    public static final String KEY = Hooks.PREFIX + "fml.scanCache";
    static final String INDEX_FILE = "scan-index.txt";
    static final String CACHE_DIR = "scan-cache";
    private static final String KEY_PREFIX = "ftsc-v1\n";
    private static final long ORPHAN_MAX_AGE_MILLIS = TimeUnit.DAYS.toMillis(14);

    private record IndexEntry(String contentId, long size, long mtime) {
    }

    private static final class SjhInspector {
        final MethodHandle getSecureJar;
        final Class<?> jarImplClass;
        final MethodHandle jarFsGetter;
        final Class<?> ufsClass;
        final MethodHandle pathFilterGetter;
        final MethodHandle basepathsGetter;

        private SjhInspector(MethodHandle getSecureJar, Class<?> jarImplClass, MethodHandle jarFsGetter,
                             Class<?> ufsClass, MethodHandle pathFilterGetter, MethodHandle basepathsGetter) {
            this.getSecureJar = getSecureJar;
            this.jarImplClass = jarImplClass;
            this.jarFsGetter = jarFsGetter;
            this.ufsClass = ufsClass;
            this.pathFilterGetter = pathFilterGetter;
            this.basepathsGetter = basepathsGetter;
        }

        static SjhInspector resolve(Instrumentation inst, Class<?> modFileClass) throws ReflectiveOperationException {
            MethodHandles.Lookup mfLookup = ModuleAccess.openAndLookup(inst, modFileClass);
            MethodHandle getSecureJar = mfLookup.unreflect(modFileClass.getMethod("getSecureJar"))
                    .asType(MethodType.methodType(Object.class, Object.class));

            ClassLoader cl = modFileClass.getClassLoader();
            Class<?> jarClass = Class.forName("cpw.mods.jarhandling.impl.Jar", false, cl);
            Class<?> ufsClass = Class.forName("cpw.mods.niofs.union.UnionFileSystem", false, cl);
            MethodHandles.Lookup jarL = ModuleAccess.openAndLookup(inst, jarClass);
            MethodHandles.Lookup ufsL = ModuleAccess.openAndLookup(inst, ufsClass);

            MethodHandle jarFsGetter;
            Field fsField = findField(jarClass, "filesystem");
            if (fsField != null) {
                jarFsGetter = jarL.unreflectGetter(fsField).asType(MethodType.methodType(Object.class, Object.class));
            } else {
                Field contentsField = jarClass.getDeclaredField("contents");
                Class<?> jciClass = contentsField.getType();
                MethodHandles.Lookup jciL = ModuleAccess.openAndLookup(inst, jciClass);
                MethodHandle cH = jarL.unreflectGetter(contentsField).asType(MethodType.methodType(Object.class, Object.class));
                MethodHandle fH = jciL.unreflectGetter(jciClass.getDeclaredField("filesystem"))
                        .asType(MethodType.methodType(Object.class, Object.class));
                jarFsGetter = MethodHandles.filterReturnValue(cH, fH);
            }

            MethodHandle pathFilterGetter = ufsL.unreflectGetter(ufsClass.getDeclaredField("pathFilter"))
                    .asType(MethodType.methodType(Object.class, Object.class));
            MethodHandle basepathsGetter = ufsL.unreflectGetter(ufsClass.getDeclaredField("basepaths"))
                    .asType(MethodType.methodType(Object.class, Object.class));

            return new SjhInspector(getSecureJar, jarClass, jarFsGetter, ufsClass, pathFilterGetter, basepathsGetter);
        }

        List<Path> extractCacheableJars(Object modFile) throws Throwable {
            Object secureJar = getSecureJar.invokeExact(modFile);
            if (secureJar == null || secureJar.getClass() != jarImplClass) {
                return null;
            }
            Object fs = jarFsGetter.invokeExact(secureJar);
            if (fs == null || fs.getClass() != ufsClass) {
                return null;
            }
            if (pathFilterGetter.invokeExact(fs) != null) {
                return null;
            }
            Object basesObj = basepathsGetter.invokeExact(fs);
            if (!(basesObj instanceof List<?> bases) || bases.isEmpty()) {
                return null;
            }
            List<Path> out = new ArrayList<>(bases.size());
            for (Object item : bases) {
                if (!(item instanceof Path p)) {
                    return null;
                }
                if (p.getFileSystem() != FileSystems.getDefault() || !Files.isRegularFile(p)) {
                    return null;
                }
                out.add(p);
            }
            return out;
        }
    }

    private final Instrumentation inst;
    private final Path stateDir;
    private final Path cacheDir;
    private final ConcurrentHashMap<String, IndexEntry> index = new ConcurrentHashMap<>();
    private final Set<String> usedKeys = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean indexDirty = new AtomicBoolean();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicBoolean reported = new AtomicBoolean();

    private final AtomicInteger hits = new AtomicInteger();
    private final AtomicInteger misses = new AtomicInteger();
    private final AtomicInteger skipped = new AtomicInteger();
    private final AtomicInteger stored = new AtomicInteger();
    private final AtomicInteger corrupt = new AtomicInteger();
    private final AtomicLong readNanos = new AtomicLong();
    private final AtomicLong writeNanos = new AtomicLong();

    private final ExecutorService writerExecutor;
    private ScheduledExecutorService expiryTimer;
    private Thread shutdownHook;
    volatile Runnable onFinishCleanup;

    private volatile ScanDataCodec.Handles codecHandles;
    private volatile SjhInspector sjhInspector;
    private volatile boolean handlesUnavailable;

    ScanCache(Instrumentation inst, Path stateDir, boolean enableLifecycleHooks) {
        this.inst = inst;
        this.stateDir = stateDir;
        this.cacheDir = stateDir.resolve(CACHE_DIR);
        loadIndex();
        this.writerExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "ForgeTurbo-ScanCacheWriter");
            t.setDaemon(true);
            return t;
        });
        if (enableLifecycleHooks) {
            this.expiryTimer = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "ForgeTurbo-ScanCacheExpiry");
                t.setDaemon(true);
                return t;
            });
            this.expiryTimer.schedule(this, 3, TimeUnit.MINUTES);
            this.shutdownHook = new Thread(this, "ForgeTurbo-ScanCacheShutdown");
            try {
                Runtime.getRuntime().addShutdownHook(this.shutdownHook);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    @Override
    public Object apply(Object[] args) {
        if (closed.get() || handlesUnavailable || args == null || args.length < 3) {
            return null;
        }
        try {
            Object op = args[0];
            if ("load".equals(op)) {
                return handleLoad(args[1], args[2]);
            }
            if ("store".equals(op)) {
                if (args[1] instanceof String key && args[2] != null) {
                    handleStore(key, args[2]);
                }
                return null;
            }
            return null;
        } catch (Throwable t) {
            skipped.incrementAndGet();
            return null;
        }
    }

    private Object handleLoad(Object modFile, Object scanData) throws Throwable {
        if (modFile == null || scanData == null) {
            skipped.incrementAndGet();
            return null;
        }
        if (!ensureHandles(modFile.getClass(), scanData.getClass())) {
            skipped.incrementAndGet();
            return null;
        }
        List<Path> jars = sjhInspector.extractCacheableJars(modFile);
        if (jars == null) {
            skipped.incrementAndGet();
            return null;
        }
        String key = computeCacheKey(jars);
        if (key == null) {
            skipped.incrementAndGet();
            return null;
        }
        usedKeys.add(key);

        Path cacheFile = cacheDir.resolve(key + ".sc");
        if (!Files.isRegularFile(cacheFile)) {
            misses.incrementAndGet();
            return key;
        }

        long t0 = System.nanoTime();
        try {
            byte[] raw = Files.readAllBytes(cacheFile);
            if (ScanDataCodec.decodeInto(codecHandles, raw, scanData)) {
                readNanos.addAndGet(System.nanoTime() - t0);
                hits.incrementAndGet();
                return Boolean.TRUE;
            }
            corrupt.incrementAndGet();
            Files.deleteIfExists(cacheFile);
        } catch (Throwable t) {
            corrupt.incrementAndGet();
            try {
                Files.deleteIfExists(cacheFile);
            } catch (IOException ignored) {
            }
        }
        misses.incrementAndGet();
        return key;
    }

    private void handleStore(String key, Object scanData) {
        ScanDataCodec.Handles h = codecHandles;
        if (h == null || closed.get()) {
            return;
        }
        long t0 = System.nanoTime();
        byte[] encoded;
        try {
            encoded = ScanDataCodec.encode(h, scanData);
        } catch (Throwable t) {
            return;
        }
        writeNanos.addAndGet(System.nanoTime() - t0);
        if (encoded == null) {
            return;
        }
        try {
            writerExecutor.execute(() -> writeCacheFile(key, encoded));
        } catch (RuntimeException ignored) {
        }
    }

    private void writeCacheFile(String key, byte[] encoded) {
        long t0 = System.nanoTime();
        try {
            Files.createDirectories(cacheDir);
            Path target = cacheDir.resolve(key + ".sc");
            Path tmp = cacheDir.resolve(key + "." + Thread.currentThread().getId() + ".tmp");
            Files.write(tmp, encoded);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            stored.incrementAndGet();
        } catch (IOException | RuntimeException ignored) {
        } finally {
            writeNanos.addAndGet(System.nanoTime() - t0);
        }
    }

    private boolean ensureHandles(Class<?> modFileClass, Class<?> scanDataClass) {
        if (codecHandles != null && sjhInspector != null) {
            return true;
        }
        synchronized (this) {
            if (handlesUnavailable) {
                return false;
            }
            if (codecHandles != null && sjhInspector != null) {
                return true;
            }
            try {
                SjhInspector sjh = SjhInspector.resolve(inst, modFileClass);
                ScanDataCodec.Handles codec = ScanDataCodec.Handles.resolve(inst, scanDataClass, modFileClass.getClassLoader());
                this.sjhInspector = sjh;
                this.codecHandles = codec;
                return true;
            } catch (Throwable t) {
                handlesUnavailable = true;
                ForgeTurboCore.log("scanCache: unsupported FML/SJH shape, disabled: " + t);
                return false;
            }
        }
    }

    String computeCacheKey(List<Path> jars) {
        MessageDigest md = sha256();
        md.update(KEY_PREFIX.getBytes(StandardCharsets.UTF_8));
        for (Path jar : jars) {
            String cid = resolveJarContentId(jar);
            if (cid == null) {
                return null;
            }
            md.update(cid.getBytes(StandardCharsets.UTF_8));
            md.update((byte) '\n');
        }
        return HexFormat.of().formatHex(md.digest(), 0, 16);
    }

    private String resolveJarContentId(Path jar) {
        long size;
        long mtime;
        try {
            BasicFileAttributes attrs = Files.readAttributes(jar, BasicFileAttributes.class);
            size = attrs.size();
            mtime = attrs.lastModifiedTime().toMillis();
        } catch (IOException | RuntimeException e) {
            return null;
        }
        String normPath = normalizeKey(jar);
        IndexEntry cached = index.get(normPath);
        if (cached != null && cached.size() == size && cached.mtime() == mtime) {
            return cached.contentId();
        }
        String digest = computeZipDirectoryDigest(jar);
        if (digest == null) {
            return null;
        }
        index.put(normPath, new IndexEntry(digest, size, mtime));
        indexDirty.set(true);
        return digest;
    }

    static String computeZipDirectoryDigest(Path jar) {
        MessageDigest md = sha256();
        byte[] meta = new byte[13];
        try (ZipFile zf = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                md.update(e.getName().getBytes(StandardCharsets.UTF_8));
                long crc = e.getCrc();
                long sz = e.getSize();
                meta[0] = 0;
                for (int k = 0; k < 4; k++) {
                    meta[1 + k] = (byte) (crc >>> (8 * k));
                }
                for (int k = 0; k < 8; k++) {
                    meta[5 + k] = (byte) (sz >>> (8 * k));
                }
                md.update(meta);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private void loadIndex() {
        Path file = stateDir.resolve(INDEX_FILE);
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\t", 4);
                if (parts.length == 4 && parts[0].length() == 64) {
                    long size = Long.parseLong(parts[1]);
                    long mtime = Long.parseLong(parts[2]);
                    index.put(parts[3], new IndexEntry(parts[0], size, mtime));
                }
            }
        } catch (IOException | RuntimeException ignored) {
            index.clear();
        }
    }

    private void saveIndex() {
        if (!indexDirty.compareAndSet(true, false)) {
            return;
        }
        StringBuilder sb = new StringBuilder("# ForgeTurbo scanCache jar content index\n");
        for (Map.Entry<String, IndexEntry> e : index.entrySet()) {
            IndexEntry v = e.getValue();
            sb.append(v.contentId()).append('\t')
                    .append(v.size()).append('\t')
                    .append(v.mtime()).append('\t')
                    .append(e.getKey()).append('\n');
        }
        try {
            Files.createDirectories(stateDir);
            Path target = stateDir.resolve(INDEX_FILE);
            Path tmp = stateDir.resolve(INDEX_FILE + ".tmp");
            Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException ignored) {
        }
    }

    private void pruneOldEntries() {
        if (!Files.isDirectory(cacheDir)) {
            return;
        }
        long now = System.currentTimeMillis();
        FileTime nowTime = FileTime.fromMillis(now);
        for (String key : usedKeys) {
            Path f = cacheDir.resolve(key + ".sc");
            if (Files.isRegularFile(f)) {
                try {
                    Files.setLastModifiedTime(f, nowTime);
                } catch (IOException ignored) {
                }
            }
        }
        try (Stream<Path> files = Files.list(cacheDir)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                String name = p.getFileName().toString();
                if (name.endsWith(".tmp")) {
                    Files.deleteIfExists(p);
                    continue;
                }
                if (!name.endsWith(".sc")) {
                    continue;
                }
                String key = name.substring(0, name.length() - 3);
                if (usedKeys.contains(key)) {
                    continue;
                }
                try {
                    long age = now - Files.getLastModifiedTime(p).toMillis();
                    if (age > ORPHAN_MAX_AGE_MILLIS) {
                        Files.deleteIfExists(p);
                    }
                } catch (IOException ignored) {
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
    }

    @Override
    public void run() {
        finish();
    }

    public void finish() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        Hooks.unregister(KEY, this);
        Runnable cleanup = onFinishCleanup;
        onFinishCleanup = null;
        if (cleanup != null) {
            try {
                cleanup.run();
            } catch (Throwable ignored) {
            }
        }
        if (expiryTimer != null) {
            expiryTimer.shutdownNow();
        }
        if (shutdownHook != null && Thread.currentThread() != shutdownHook) {
            try {
                Runtime.getRuntime().removeShutdownHook(shutdownHook);
            } catch (IllegalStateException ignored) {
            }
        }
        writerExecutor.shutdown();
        try {
            writerExecutor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        saveIndex();
        pruneOldEntries();
        if (reported.compareAndSet(false, true)) {
            String msg = report();
            Hooks.report("scanCache", msg);
            ForgeTurboCore.log(msg);
        }
    }

    int hits() {
        return hits.get();
    }

    int misses() {
        return misses.get();
    }

    int stored() {
        return stored.get();
    }

    int skipped() {
        return skipped.get();
    }

    int corrupt() {
        return corrupt.get();
    }

    String report() {
        int h = hits.get();
        int m = misses.get();
        int total = h + m;
        return "scanCache: hits=" + h + "/" + total
                + ", stored=" + stored.get()
                + ", skipped=" + skipped.get()
                + (corrupt.get() > 0 ? ", corrupt=" + corrupt.get() : "")
                + ", read=" + (readNanos.get() / 1_000_000L) + "ms"
                + ", write=" + (writeNanos.get() / 1_000_000L) + "ms";
    }

    private static Field findField(Class<?> cls, String name) {
        try {
            return cls.getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static String normalizeKey(Path p) {
        return p.toAbsolutePath().normalize().toString();
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
