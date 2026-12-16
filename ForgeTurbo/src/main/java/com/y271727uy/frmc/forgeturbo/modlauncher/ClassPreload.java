package com.y271727uy.frmc.forgeturbo.modlauncher;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;

import java.io.IOException;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * 类预加载：主线程从“启动目标”到标题界面要串行加载几万个游戏类（变换 + 定义），占关键路径十几秒。
 * <p>
 * 记录：没有可用列表时，记下主线程上由游戏类加载器（ModLauncher 的 TransformingClassLoader）首次定义的类名（按顺序），
 * 到标题界面（FRMC 调停止钩子）或超时为止，写入 {@code <gameDir>/.forgeturbo/preload-classes.txt}，兼容旧版指纹头，跨设备直接使用。
 * <p>
 * 预加载：分阶段模式等待 Forge 模组构造线程出现，且主线程已确认 Mixin DEFAULT 就绪，
 * 由后台线程按列表顺序 {@code Class.forName(name, false, 游戏类加载器)}：只加载、不初始化，静态初始化顺序不变。
 * 不并行修改 Mixin 状态。预加载与正常加载可能竞争 Mixin 锁，保留死锁检测。
 * <p>
 * 停止条件：列表跑完、停止钩子、Mixin 已注册配置数变化（防止晚注册的配置漏掉已提前加载的类）、
 * 任何不是“类不存在”的加载错误（之后主线程会按原样再加载一次、照原样报错）。
 */
public final class ClassPreload implements ClassFileTransformer {
    public static final String STOP_HOOK_KEY = Hooks.PREFIX + "classPreload.stop";
    static final String GAME_LOADER = "cpw.mods.modlauncher.TransformingClassLoader";
    static final String HEADER = "# ForgeTurbo class preload list v1";
    static final String FINGERPRINT = "fingerprint=";
    private static final int MAX_RECORDED = 200_000;
    private static final long MAX_RECORD_NANOS = TimeUnit.MINUTES.toNanos(5);

    private final Path file;
    private final Path disabledMarker;
    private final String loaderName;
    private final String mainName;
    private final String fingerprint;
    private final List<String> planned;
    private final String planState;
    private final int threads;

    /** 栈上出现这个类的帧 = 正在变换另一个类（嵌套加载）。 */
    String transformerFrame = "cpw.mods.modlauncher.ClassTransformer";
    /** 能否开始预加载：Mixin 没有未访问（未选择）的配置。 */
    java.util.function.Predicate<ClassLoader> readyCheck = ClassPreload::mixinSelected;
    private final AtomicInteger skippedNested = new AtomicInteger();
    private volatile boolean started;
    private boolean staged;
    private volatile boolean ready;
    private volatile boolean construct;
    private volatile Instrumentation owner;
    private final AtomicInteger early = new AtomicInteger();
    private final AtomicInteger contended = new AtomicInteger();
    private final AtomicInteger samples = new AtomicInteger();
    private volatile long firstDefine;

    ClassPreload staged(boolean enabled) {
        staged = enabled;
        return this;
    }

    private volatile Thread mainThread;
    private volatile ClassLoader gameLoader;
    private volatile boolean recording;
    private volatile boolean stopped;
    private volatile String stopReason = "running";
    private long startNanos;
    private final List<String> recorded = new ArrayList<>();
    private final AtomicInteger next = new AtomicInteger();
    private final AtomicInteger preloaded = new AtomicInteger();
    private final AtomicInteger missing = new AtomicInteger();
    private final AtomicInteger mainDefined = new AtomicInteger();
    private volatile long preloadDoneNanos;
    private final AtomicInteger running = new AtomicInteger();

    ClassPreload(Path file, String fingerprint, List<String> planned, String planState, int threads,
                 String loaderName, String mainName) {
        this.file = file;
        this.disabledMarker = file.resolveSibling("preload-disabled.txt");
        this.loaderName = loaderName;
        this.mainName = mainName;
        this.recording = planned == null;
        this.fingerprint = fingerprint;
        this.planned = planned;
        this.planState = planState;
        this.threads = threads;
    }

    public static void install(Instrumentation inst, Path gameDir) throws IOException {
        if (gameDir == null) {
            ForgeTurboCore.log("classPreload: no game dir, skipped");
            return;
        }
        Path file = gameDir.resolve(".forgeturbo").resolve("preload-classes.txt");
        Path marker = file.resolveSibling("preload-disabled.txt");
        if (Files.exists(marker)) {
            ForgeTurboCore.log("classPreload: disabled by " + marker + " (written after a deadlock; delete it to retry)");
            return;
        }
        boolean staged = !"false".equalsIgnoreCase(System.getProperty("forgeturbo.classPreload.staged"));
        // The list is a portable hint. Ignore legacy fingerprint headers, even across JVMs and mod updates.
        String fingerprint = "portable";
        List<String> planned = readPlan(file);
        String state = planned == null ? "no usable list, recording" : "list ok (" + planned.size() + " classes, portable)";
        int threads = Math.max(1, Math.min(4, Integer.getInteger("forgeturbo.classPreload.threads", staged ? 1 : 2)));
        ClassPreload preload = new ClassPreload(file, fingerprint, planned, state, threads, GAME_LOADER, "main");
        preload.staged(staged);
        preload.owner = inst;
        state += ", staged=" + staged + ", threads=" + threads;
        Hooks.register(STOP_HOOK_KEY, (Supplier<String>) () -> preload.finish("stop hook (title screen / server started)"));
        inst.addTransformer(preload, false);
        ForgeTurboCore.log("classPreload: " + state);
    }

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain protectionDomain, byte[] classfileBuffer) {
        if (stopped || classBeingRedefined != null || className == null || loader == null) {
            return null;
        }
        Thread current = Thread.currentThread();
        if (mainThread == null) {
            if (!mainName.equals(current.getName()) || !loaderName.equals(loader.getClass().getName())) {
                return null;
            }
            begin(current, loader);
        }
        if (loader != gameLoader) return null;
        boolean main = current == mainThread;
        if (main) mainDefined.incrementAndGet();
        if (staged && !construct) {
            if (main) {
                early.incrementAndGet();
                if (planned != null && !ready && !nestedInTransform()) ready = readyCheck.test(loader);
                return null;
            }
            if (!current.getName().startsWith("modloading-worker-") || nestedInTransform()) return null;
            construct = true;
        }
        if (!started && planned != null && !planned.isEmpty() && !stopped
                && (main || (staged && ready && current.getName().startsWith("modloading-worker-")))
                && !nestedInTransform() && (main ? readyCheck.test(loader) : ready)) {
            startPreload(loader);
        }
        if (!main) return null;
        if (recording && keep(className)) {
            if (nestedInTransform()) {
                // 在另一个类的变换（Mixin 全局锁、coremod 等）里加载的类：以后主线程会在锁内需要它，
                // 后台线程若同时持有它的加载锁、又等 Mixin 锁，就会死锁。不预加载这种类。
                skippedNested.incrementAndGet();
                return null;
            }
            boolean full;
            synchronized (recorded) {
                recorded.add(className.replace('/', '.'));
                full = recorded.size() >= MAX_RECORDED;
            }
            if (full || System.nanoTime() - startNanos > MAX_RECORD_NANOS) {
                // 不在类定义回调里做文件 I/O
                Thread writer = new Thread(() -> finish(full ? "record limit" : "record timeout"), "ForgeTurbo-PreloadWriter");
                writer.setDaemon(true);
                recording = false;
                writer.start();
            }
        }
        return null;
    }

    /** 主线程定义第一个游戏类：开始记录。预加载要等 Mixin 选完配置（见 {@link #startPreload}）。 */
    private synchronized void begin(Thread main, ClassLoader loader) {
        if (mainThread != null) {
            return;
        }
        gameLoader = loader;
        startNanos = System.nanoTime();
        firstDefine = startNanos;
        mainThread = main;
    }

    /**
     * 由已确认就绪的主线程或首次非嵌套的模组构造回调启动。
     * Mixin 首次处理类时在锁内选择配置并加载各配置的插件类；若后台线程先进入，就会和加载同一插件类的线程互相等待。
     */
    private synchronized void startPreload(ClassLoader loader) {
        if (started || stopped) {
            return;
        }
        started = true;
        startNanos = System.nanoTime();
        {
            int configs = mixinConfigCount(loader);
            for (int i = 0; i < threads; i++) {
                Thread t = new Thread(() -> preloadLoop(configs), "ForgeTurbo-Preload-" + i);
                t.setDaemon(true);
                t.setContextClassLoader(loader);
                running.incrementAndGet();
                t.start();
            }
            Thread watchdog = new Thread(this::watchdog, "ForgeTurbo-PreloadWatchdog");
            watchdog.setDaemon(true);
            watchdog.start();
        }
    }

    /**
     * Mixin 的 applyMixins 是全局锁，且在类加载锁之内进入；若某个扩展/插件在锁内又加载游戏类，
     * 与并发加载的线程就可能锁顺序相反而死锁（原版并行构造阶段同样存在此风险）。死锁无法解开，
     * 这里只做到：记录线程栈，并写禁用标记，下次启动不再预加载。
     */
    private void watchdog() {
        try {
            java.lang.management.ThreadMXBean mx = java.lang.management.ManagementFactory.getThreadMXBean();
            while (running.get() > 0) {
                Thread.sleep(2000);
                long[] ids = mx.findDeadlockedThreads();
                if (ids == null) {
                    continue;
                }
                StringBuilder dump = new StringBuilder();
                boolean ours = false;
                for (java.lang.management.ThreadInfo info : mx.getThreadInfo(ids, true, true)) {
                    if (info == null) {
                        continue;
                    }
                    ours |= info.getThreadName().startsWith("ForgeTurbo-Preload-");
                    dump.append(info);
                }
                if (ours) {
                    String text = "classPreload: DEADLOCK involving preload threads; preloading disabled for future launches.\n" + dump;
                    ForgeTurboCore.log(text);
                    try {
                        Files.createDirectories(disabledMarker.getParent());
                        Files.writeString(disabledMarker, text, StandardCharsets.UTF_8);
                    } catch (IOException ignored) {
                        // 日志里已有
                    }
                    return;
                }
            }
        } catch (Throwable t) {
            ForgeTurboCore.log("classPreload: watchdog unavailable: " + t);
        }
    }

    // Observe only direct monitor contention. Never enable VM-wide contention timing.
    private void sampleContention() {
        try {
            var info = java.lang.management.ManagementFactory.getThreadMXBean().getThreadInfo(mainThread.getId());
            if (info == null) return;
            samples.incrementAndGet();
            String holder = info.getLockOwnerName();
            if (info.getThreadState() == Thread.State.BLOCKED && holder != null && holder.startsWith("ForgeTurbo-Preload-")) {
                contended.incrementAndGet();
                java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(2));
            }
        } catch (RuntimeException | LinkageError ignored) { /* optional diagnostics */ }
    }

    private void preloadLoop(int mixinConfigs) {
        ClassLoader loader = gameLoader;
        try {
            while (!stopped) {
                int i = next.getAndIncrement();
                if (i >= planned.size()) {
                    break;
                }
                if ((i & 255) == 0 && mixinConfigs >= 0 && mixinConfigCount(loader) != mixinConfigs) {
                    stop("mixin configs changed after preload start (" + mixinConfigs + " -> " + mixinConfigCount(loader) + ")");
                    break;
                }
                if (staged && (i & 63) == 0) sampleContention();
                if (stopped) break;
                String name = planned.get(i);
                try {
                    Class.forName(name, false, loader);
                    preloaded.incrementAndGet();
                } catch (Throwable t) {
                    if (onlyMissing(t)) {
                        missing.incrementAndGet();
                    } else {
                        stop("error preloading " + name + ": " + t);
                        ForgeTurboCore.log("classPreload: stopped, main thread will load " + name + " itself: " + t);
                        break;
                    }
                }
            }
        } finally {
            if (running.decrementAndGet() == 0) {
                preloadDoneNanos = System.nanoTime();
                if (!stopped) {
                    stopReason = "list done";
                }
            }
        }
    }

    /** 测试用：等预加载线程全部结束。 */
    boolean awaitPreload(long millis) throws InterruptedException {
        long end = System.currentTimeMillis() + millis;
        while (running.get() > 0 || (planned != null && !started)) {
            if (System.currentTimeMillis() > end) {
                return false;
            }
            Thread.sleep(5);
        }
        return true;
    }

    String stopReason() {
        return stopReason;
    }

    int preloadedCount() {
        return preloaded.get();
    }

    int missingCount() {
        return missing.get();
    }

    private void stop(String reason) {
        if (!stopped) {
            stopped = true;
            stopReason = reason;
        }
    }

    /** 停止预加载和记录；需要时写列表。可重复调用，返回统计。 */
    synchronized String finish(String reason) {
        boolean wasRecording = planned == null && (recording || !stopped);
        stop(reason);
        recording = false;
        String written = "";
        if (wasRecording && mainThread != null) {
            List<String> copy;
            synchronized (recorded) {
                copy = new ArrayList<>(recorded);
            }
            if (!copy.isEmpty()) {
                try {
                    write(file, fingerprint, copy);
                    written = ", wrote " + copy.size() + " classes for next launch";
                } catch (IOException e) {
                    written = ", failed to write list: " + e;
                }
                synchronized (recorded) {
                    recorded.clear();
                }
            }
        }
        Instrumentation registration = owner;
        owner = null;
        if (registration != null) registration.removeTransformer(this);
        System.getProperties().remove(STOP_HOOK_KEY);
        String report = report() + written;
        ForgeTurboCore.log(report);
        return report;
    }

    private String report() {
        StringBuilder sb = new StringBuilder("classPreload: ").append(planState);
        if (planned != null) {
            sb.append(", preloaded ").append(preloaded.get()).append(", missing ").append(missing.get());
            if (preloadDoneNanos != 0) {
                sb.append(", done after ").append(TimeUnit.NANOSECONDS.toMillis(preloadDoneNanos - startNanos)).append(" ms");
            }
            sb.append(", stop: ").append(stopReason);
        }
        if (staged) {
            sb.append(", staged, workers=").append(threads).append(", earlyMain=").append(early.get())
                    .append(", mainBlockedByPreloadSamples=").append(contended.get()).append('/').append(samples.get());
            if (started) sb.append(", startOffsetMs=").append(TimeUnit.NANOSECONDS.toMillis(startNanos - firstDefine));
            if (!construct) sb.append(", no mod-loading worker observed");
        }
        if (planned != null && !started && (!staged || construct)) {
            sb.append(", never started (mixin not selected)");
        }
        if (planned == null) {
            sb.append(", skipped ").append(skippedNested.get()).append(" nested in transforms");
        }
        sb.append(", main thread defined ").append(mainDefined.get()).append(" game classes itself");
        return sb.toString();
    }

    /** 只有“类不存在”一类（整条原因链都是 ClassNotFound / NoClassDefFound）才跳过继续。 */
    static boolean onlyMissing(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (!(c instanceof ClassNotFoundException) && !(c instanceof NoClassDefFoundError)) {
                return false;
            }
            if (c.getCause() == c) {
                break;
            }
        }
        return true;
    }

    /** 不记录：隐藏类 / lambda，按名字按需生成的类（eventbus 监听器包装、Mixin synthetic）。 */
    static boolean keep(String internalName) {
        if (internalName.contains("$$Lambda") || internalName.contains("/0x") || internalName.startsWith("org/spongepowered/asm/synthetic/")) {
            return false;
        }
        int slash = internalName.lastIndexOf('/');
        return !internalName.startsWith("__", slash + 1);
    }

    private boolean nestedInTransform() {
        String frame = transformerFrame;
        return StackWalker.getInstance().walk(s -> s.anyMatch(f -> f.getClassName().equals(frame)));
    }

    /**
     * Mixin 的处理器已在 DEFAULT 环境下选好并准备完配置。只看“未访问配置数为 0”不够：
     * PREINIT 阶段的选择已把配置全部标记为访问过，进入 DEFAULT 时处理器还会在全局锁内再选一次（并加载插件类）。
     * 所以读处理器私有的 currentEnvironment（Mixin 是自动模块，包对所有模块开放）。
     */
    private static boolean mixinSelected(ClassLoader loader) {
        try {
            Class<?> envClass = Class.forName("org.spongepowered.asm.mixin.MixinEnvironment", false, loader);
            Object defaultEnv = envClass.getMethod("getDefaultEnvironment").invoke(null);
            if (envClass.getMethod("getCurrentEnvironment").invoke(null) != defaultEnv) {
                return false;
            }
            Object transformer = envClass.getMethod("getActiveTransformer").invoke(defaultEnv);
            if (transformer == null) {
                return false;
            }
            java.lang.reflect.Field processorField = transformer.getClass().getDeclaredField("processor");
            processorField.setAccessible(true);
            Object processor = processorField.get(transformer);
            java.lang.reflect.Field envField = processor.getClass().getDeclaredField("currentEnvironment");
            envField.setAccessible(true);
            if (envField.get(processor) != defaultEnv) {
                return false;
            }
            Class<?> mixins = Class.forName("org.spongepowered.asm.mixin.Mixins", false, loader);
            return Integer.valueOf(0).equals(mixins.getMethod("getUnvisitedCount").invoke(null));
        } catch (Throwable t) {
            return false;
        }
    }

    private static int mixinConfigCount(ClassLoader loader) {
        try {
            Class<?> mixins = Class.forName("org.spongepowered.asm.mixin.Mixins", false, loader);
            Object configs = mixins.getMethod("getConfigs").invoke(null);
            return configs instanceof java.util.Collection<?> c ? c.size() : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** mods 目录下 jar 的文件名、大小、修改时间（按名字排序）的 SHA-256，外加 Java 主版本。 */
    static String fingerprint(Path mods) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(("java " + Runtime.version().feature() + "\n").getBytes(StandardCharsets.UTF_8));
            if (Files.isDirectory(mods)) {
                List<Path> jars;
                try (Stream<Path> s = Files.list(mods)) {
                    jars = s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                            .filter(Files::isRegularFile)
                            .sorted()
                            .toList();
                }
                for (Path jar : jars) {
                    String line = jar.getFileName() + "|" + Files.size(jar) + "|" + Files.getLastModifiedTime(jar).toMillis() + "\n";
                    digest.update(line.getBytes(StandardCharsets.UTF_8));
                }
            }
            return HexFormat.of().formatHex(digest.digest(), 0, 16);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    static List<String> readPlan(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return null;
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            List<String> names = lines.map(String::strip)
                    .filter(n -> !n.isEmpty() && !n.startsWith("#") && !n.startsWith(FINGERPRINT))
                    .filter(n -> keep(n.replace('.', '/')))
                    .limit(MAX_RECORDED).toList();
            return names.isEmpty() ? null : names;
        }
    }

    static void write(Path file, String fingerprint, List<String> classes) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        List<String> lines = new ArrayList<>(classes.size() + 2);
        lines.add(HEADER);
        lines.add(FINGERPRINT + fingerprint);
        lines.addAll(classes);
        Files.write(tmp, lines, StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
