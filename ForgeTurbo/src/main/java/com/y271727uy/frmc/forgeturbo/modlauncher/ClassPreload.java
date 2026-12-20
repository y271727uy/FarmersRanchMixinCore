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
 * 类预加载：主线程从“启动目标”到标题界面要串行加载数万个游戏类，占关键路径显著时间。
 * <p>
 * 默认使用 <b>direct（无锁直定义）</b> 模式：
 * <ul>
 *   <li>通过 {@link ModLauncherBridge} 利用 {@code Instrumentation.redefineModule}（跨 Java 17~25+ 零 Unsafe 警告）
 *       绑定 SJH 与 {@code ClassLoader.defineClass}，在主线程冻结 ModLauncher / Forge / Mixin / Connector 快照；</li>
 *   <li>后台线程只定义已证明无任何变换器修改的字节码，父类型递归优先 + 延迟队列，绝不进入 Mixin 全局锁，
 *       从构造上消除死锁与主线程抢锁；</li>
 *   <li>支持 Sinytra Connector（自动排除虚拟模块、带 {@code pathFilter} 的重映射模块、{@code net.minecraft.} 前缀与
 *       {@code LenientRuntimeEnumExtender}）；</li>
 *   <li>内置连续不完整启动熔断标记、Zip Central Directory 内容指纹与定期/高失效率自动重录。</li>
 * </ul>
 * 可通过 {@code -Dforgeturbo.classPreload.mode=legacy} 切回旧版 {@code Class.forName} 预加载模式。
 */
public final class ClassPreload implements ClassFileTransformer {
    public static final String STOP_HOOK_KEY = Hooks.PREFIX + "classPreload.stop";
    static final String GAME_LOADER = "cpw.mods.modlauncher.TransformingClassLoader";
    static final String SJH_DEFINE_CLASS = "cpw.mods.cl.ModuleClassLoader";
    static final String SJH_DEFINE_METHOD = "readerToClass";
    static final String HEADER = "# ForgeTurbo class preload list v1";
    static final String FINGERPRINT = "fingerprint=";
    private static final int MAX_RECORDED = 200_000;
    private static final long MAX_RECORD_NANOS = TimeUnit.MINUTES.toNanos(5);

    private final Path file;
    private final Path stateDir;
    private final Path disabledMarker;
    private final String loaderName;
    private final String mainName;
    private final String fingerprint;
    private final List<String> planned;
    private final String planState;
    private final int threads;

    /** 栈上出现这个类的帧 = 正在变换另一个类（嵌套加载）。 */
    String transformerFrame = "cpw.mods.modlauncher.ClassTransformer";
    /** 能否开始预加载：Mixin 已在 DEFAULT 环境完成配置选择。 */
    java.util.function.Predicate<ClassLoader> readyCheck = this::mixinSelected;
    /** 可测试注入：Direct 模式创建后台引擎。 */
    DirectBackendFactory directBackendFactory = (inst, loader, plan) -> ModLauncherBridge.bindAndSnapshot(inst, loader, plan);

    @FunctionalInterface
    interface DirectBackendFactory {
        ModLauncherBridge.BindOutcome create(Instrumentation inst, ClassLoader loader, List<String> plan);
    }

    private final AtomicInteger skippedNested = new AtomicInteger();
    private final AtomicInteger skippedNonOwnDefine = new AtomicInteger();
    private volatile boolean started;
    private boolean staged;
    private boolean directMode;
    private boolean persistState;
    private boolean requireSjhDefineFrame;
    private PreloadState.JarSetFingerprint jarFingerprint;
    private PreloadState.LaunchState launchState;
    private int uncleanStreak;
    private int configuredStopSeconds;
    private volatile boolean ready;
    private volatile boolean construct;
    private volatile Instrumentation owner;
    private volatile DirectPreloadWorker directWorker;
    private volatile String directSummary;
    private final AtomicInteger early = new AtomicInteger();
    private final AtomicInteger contended = new AtomicInteger();
    private final AtomicInteger samples = new AtomicInteger();
    private volatile long firstDefine;

    ClassPreload staged(boolean enabled) {
        this.staged = enabled;
        return this;
    }

    ClassPreload direct(boolean enabled) {
        this.directMode = enabled;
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
        this.stateDir = file.getParent();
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
        Path stateDir = gameDir.resolve(".forgeturbo");
        Path file = stateDir.resolve("preload-classes.txt");
        Path marker = file.resolveSibling("preload-disabled.txt");
        if (Files.exists(marker)) {
            ForgeTurboCore.log("classPreload: disabled by " + marker + " (written after a deadlock; delete it to retry)");
            return;
        }

        String mode = System.getProperty("forgeturbo.classPreload.mode", "direct").trim().toLowerCase(Locale.ROOT);
        boolean direct = !"legacy".equals(mode);

        int threads = resolveThreadCount(direct);
        if (threads <= 0) {
            ForgeTurboCore.log("classPreload: off (available CPUs=" + Runtime.getRuntime().availableProcessors() + " < 4)");
            return;
        }

        boolean portableMode = Boolean.getBoolean("forgeturbo.classPreload.portable");
        int recordEvery = Math.max(0, Integer.getInteger("forgeturbo.classPreload.recordEvery", PreloadState.DEFAULT_RECORD_EVERY));
        int stopSeconds = Integer.getInteger("forgeturbo.classPreload.stopSeconds", 0);

        List<Path> modJars = listModJars(gameDir.resolve("mods"));
        PreloadState.JarSetFingerprint jarFp = PreloadState.JarSetFingerprint.capture(modJars, stateDir);
        String currentFp = portableMode ? "portable" : jarFp.digest();

        // 连续 2 次不完整启动自动熔断（仅针对当前 mod 集合指纹）
        int streak = PreloadState.uncleanStreak(stateDir, currentFp);
        if (streak >= PreloadState.UNCLEAN_LIMIT) {
            ForgeTurboCore.log("classPreload: off after " + streak
                    + " incomplete launches in a row (delete " + stateDir.resolve(PreloadState.RUNNING_MARKER)
                    + " or update mods to retry)");
            return;
        }

        PreloadState.LaunchState launchState = PreloadState.readLaunchState(stateDir);
        PlanRead read = readPlanWithHeader(file);
        List<String> planned = null;
        String stateDesc;
        if (read == null) {
            stateDesc = "no usable list, recording";
        } else if (portableMode || read.portable) {
            planned = read.names;
            currentFp = "portable";
            stateDesc = "list ok (" + planned.size() + " classes, portable)";
        } else if (!currentFp.equals(read.fingerprint)) {
            stateDesc = "mod set changed, re-recording";
        } else if (launchState.shouldReRecord(currentFp, recordEvery)) {
            stateDesc = launchState.staleLastReplay
                    ? "previous list mostly stale, re-recording"
                    : "periodic refresh (" + launchState.launchesSinceRecord + " launches), re-recording";
        } else {
            planned = read.names;
            stateDesc = "list ok (" + planned.size() + " classes)";
        }

        boolean staged = !direct && !"false".equalsIgnoreCase(System.getProperty("forgeturbo.classPreload.staged"));
        ClassPreload preload = new ClassPreload(file, currentFp, planned, stateDesc, threads, GAME_LOADER, "main");
        preload.direct(direct);
        preload.staged(staged);
        preload.persistState = true;
        preload.requireSjhDefineFrame = direct;
        preload.jarFingerprint = jarFp;
        preload.launchState = launchState;
        preload.uncleanStreak = streak;
        preload.configuredStopSeconds = stopSeconds;
        preload.owner = inst;

        String info = stateDesc + ", mode=" + (direct ? "direct" : "legacy")
                + (direct ? "" : ", staged=" + staged)
                + ", threads=" + threads;
        Hooks.register(STOP_HOOK_KEY, (Supplier<String>) () -> preload.finish("stop hook (title screen / server started)"));
        inst.addTransformer(preload, false);
        ForgeTurboCore.log("classPreload: " + info);
    }

    private static int resolveThreadCount(boolean direct) {
        String raw = System.getProperty("forgeturbo.classPreload.threads");
        if (raw != null && !raw.isBlank()) {
            try {
                int v = Integer.parseInt(raw.trim());
                return Math.max(0, Math.min(4, v));
            } catch (NumberFormatException ignored) {
            }
        }
        if (!direct) {
            boolean staged = !"false".equalsIgnoreCase(System.getProperty("forgeturbo.classPreload.staged"));
            return staged ? 1 : 2;
        }
        int cpus = Runtime.getRuntime().availableProcessors();
        if (cpus < 4) {
            return 0;
        }
        return cpus < 8 ? 1 : 2;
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
        if (loader != gameLoader) {
            return null;
        }
        boolean main = current == mainThread;
        if (main) {
            mainDefined.incrementAndGet();
        }
        if (staged && !construct) {
            if (main) {
                early.incrementAndGet();
                if (planned != null && !ready && !nestedInTransform()) {
                    ready = readyCheck.test(loader);
                }
                return null;
            }
            if (!current.getName().startsWith("modloading-worker-") || nestedInTransform()) {
                return null;
            }
            construct = true;
        }
        if (!started && planned != null && !planned.isEmpty() && !stopped
                && (main || (staged && ready && current.getName().startsWith("modloading-worker-")))
                && !nestedInTransform() && (main ? readyCheck.test(loader) : ready)) {
            startPreload(loader);
        }
        if (!main) {
            return null;
        }
        if (recording && keep(className)) {
            if (nestedInTransform()) {
                skippedNested.incrementAndGet();
                return null;
            }
            if (requireSjhDefineFrame && !inSjhReaderToClass()) {
                skippedNonOwnDefine.incrementAndGet();
                return null;
            }
            boolean full;
            synchronized (recorded) {
                recorded.add(className.replace('/', '.'));
                full = recorded.size() >= MAX_RECORDED;
            }
            if (full || System.nanoTime() - startNanos > MAX_RECORD_NANOS) {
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
     * 启动后台预加载：
     * - direct 模式：在主线程冻结 ModLauncher/SJH/Mixin/Forge/Connector 快照并启动无锁直定义线程，同时卸载本 transformer；
     * - legacy 模式：启动旧版 {@code Class.forName} 后台线程与死锁 watchdog。
     */
    private synchronized void startPreload(ClassLoader loader) {
        if (started || stopped) {
            return;
        }
        started = true;
        startNanos = System.nanoTime();

        if (directMode) {
            startDirectPreload(loader);
            return;
        }

        if (persistState) {
            PreloadState.markRunning(stateDir, fingerprint, uncleanStreak + 1);
        }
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

    private void startDirectPreload(ClassLoader loader) {
        ModLauncherBridge.BindOutcome outcome = directBackendFactory.create(owner, loader, planned);
        if (outcome == null || outcome.bridge == null) {
            String reason = outcome == null ? "bridge unavailable" : outcome.refusalReason;
            stop("direct off (" + reason + ")");
            detachTransformer();
            ForgeTurboCore.log("classPreload: direct mode off (" + reason + "); game launch unaffected");
            return;
        }
        ModLauncherBridge bridge = outcome.bridge;
        directSummary = bridge.summary;
        bridge.prewarmOnMain();

        long prevMillis = launchState != null ? launchState.recordedStartupMillis : 0L;
        long capSeconds = PreloadState.computeCapSeconds(configuredStopSeconds, prevMillis);
        long deadline = startNanos + TimeUnit.SECONDS.toNanos(capSeconds);

        if (persistState) {
            PreloadState.markRunning(stateDir, fingerprint, uncleanStreak + 1);
        }
        DirectPreloadWorker worker = new DirectPreloadWorker(bridge, planned.toArray(new String[0]), threads, deadline);
        directWorker = worker;
        worker.start();
        // Direct 模式启动后主线程无需再进入本 transformer
        detachTransformer();
        ForgeTurboCore.log("classPreload: direct started (" + bridge.summary + ", cap=" + capSeconds + "s, threads=" + threads + ")");
    }

    private void detachTransformer() {
        Instrumentation reg = owner;
        owner = null;
        if (reg != null) {
            try {
                reg.removeTransformer(this);
            } catch (RuntimeException ignored) {
            }
        }
    }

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
                    }
                    return;
                }
            }
        } catch (Throwable t) {
            ForgeTurboCore.log("classPreload: watchdog unavailable: " + t);
        }
    }

    private void sampleContention() {
        try {
            var info = java.lang.management.ManagementFactory.getThreadMXBean().getThreadInfo(mainThread.getId());
            if (info == null) {
                return;
            }
            samples.incrementAndGet();
            String holder = info.getLockOwnerName();
            if (info.getThreadState() == Thread.State.BLOCKED && holder != null && holder.startsWith("ForgeTurbo-Preload-")) {
                contended.incrementAndGet();
                java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(2));
            }
        } catch (RuntimeException | LinkageError ignored) {
        }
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
                if (staged && (i & 63) == 0) {
                    sampleContention();
                }
                if (stopped) {
                    break;
                }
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
        while (planned != null && !started && !stopped) {
            if (System.currentTimeMillis() > end) {
                return false;
            }
            Thread.sleep(5);
        }
        DirectPreloadWorker dw = directWorker;
        if (dw != null) {
            long left = Math.max(1L, end - System.currentTimeMillis());
            return dw.awaitFinished(left);
        }
        while (running.get() > 0) {
            if (System.currentTimeMillis() > end) {
                return false;
            }
            Thread.sleep(5);
        }
        return true;
    }

    String stopReason() {
        DirectPreloadWorker dw = directWorker;
        if (dw != null) {
            return dw.stopReasonText();
        }
        return stopReason;
    }

    int preloadedCount() {
        DirectPreloadWorker dw = directWorker;
        return dw != null ? dw.defined.get() : preloaded.get();
    }

    int missingCount() {
        DirectPreloadWorker dw = directWorker;
        return dw != null ? dw.stale.get() : missing.get();
    }

    private void stop(String reason) {
        if (!stopped) {
            stopped = true;
            stopReason = reason;
        }
    }

    /** 停止预加载和记录；需要时写列表并更新状态。可重复调用，返回统计。 */
    synchronized String finish(String reason) {
        boolean wasRecording = planned == null && (recording || !stopped);
        stop(reason);
        recording = false;
        DirectPreloadWorker dw = directWorker;
        if (dw != null) {
            dw.requestStop(DirectPreloadWorker.STOP_HOOK);
        }
        long finishedNanos = System.nanoTime();
        long startupMillis = firstDefine != 0L ? TimeUnit.NANOSECONDS.toMillis(finishedNanos - firstDefine) : 0L;

        String written = "";
        if (wasRecording && mainThread != null) {
            List<String> copy;
            synchronized (recorded) {
                copy = new ArrayList<>(recorded);
            }
            if (!copy.isEmpty()) {
                try {
                    String writeFp = fingerprint;
                    if (jarFingerprint != null && !"portable".equals(writeFp)) {
                        jarFingerprint.completeAndSave(stateDir);
                        writeFp = jarFingerprint.digest();
                    }
                    write(file, writeFp, copy);
                    written = ", wrote " + copy.size() + " classes for next launch";
                    if (persistState && stateDir != null) {
                        PreloadState.LaunchState st = new PreloadState.LaunchState();
                        st.fingerprint = writeFp;
                        st.launchesSinceRecord = 0;
                        st.recordedStartupMillis = startupMillis;
                        st.staleLastReplay = false;
                        PreloadState.writeLaunchState(stateDir, st);
                    }
                } catch (IOException e) {
                    written = ", failed to write list: " + e;
                }
                synchronized (recorded) {
                    recorded.clear();
                }
            }
        } else if (persistState && started && stateDir != null) {
            PreloadState.clearRunning(stateDir);
            PreloadState.LaunchState st = launchState != null && fingerprint.equals(launchState.fingerprint)
                    ? launchState
                    : new PreloadState.LaunchState();
            st.fingerprint = fingerprint;
            st.launchesSinceRecord++;
            st.staleLastReplay = dw != null && dw.isMostlyStale();
            PreloadState.writeLaunchState(stateDir, st);
            final PreloadState.JarSetFingerprint jfp = jarFingerprint;
            if (jfp != null) {
                Thread cacheWriter = new Thread(() -> jfp.saveCache(stateDir), "ForgeTurbo-PreloadCacheWriter");
                cacheWriter.setDaemon(true);
                cacheWriter.start();
            }
        }

        detachTransformer();
        System.getProperties().remove(STOP_HOOK_KEY);
        String report = report() + written;
        ForgeTurboCore.log(report);
        return report;
    }

    private String report() {
        StringBuilder sb = new StringBuilder("classPreload: ").append(planState);
        DirectPreloadWorker dw = directWorker;
        if (dw != null) {
            sb.append(", mode=direct (").append(dw.formatStats()).append(')');
            if (directSummary != null) {
                sb.append(" [").append(directSummary).append(']');
            }
        } else if (planned != null) {
            if (directMode) {
                sb.append(", mode=direct");
            }
            sb.append(", preloaded ").append(preloaded.get()).append(", missing ").append(missing.get());
            if (preloadDoneNanos != 0) {
                sb.append(", done after ").append(TimeUnit.NANOSECONDS.toMillis(preloadDoneNanos - startNanos)).append(" ms");
            }
            sb.append(", stop: ").append(stopReason);
        }
        if (staged) {
            sb.append(", staged, workers=").append(threads).append(", earlyMain=").append(early.get())
                    .append(", mainBlockedByPreloadSamples=").append(contended.get()).append('/').append(samples.get());
            if (started) {
                sb.append(", startOffsetMs=").append(TimeUnit.NANOSECONDS.toMillis(startNanos - firstDefine));
            }
            if (!construct) {
                sb.append(", no mod-loading worker observed");
            }
        }
        if (planned != null && !started && (!staged || construct)) {
            sb.append(", never started (mixin not selected)");
        }
        if (planned == null) {
            sb.append(", skipped ").append(skippedNested.get()).append(" nested in transforms");
            if (skippedNonOwnDefine.get() > 0) {
                sb.append(", skipped ").append(skippedNonOwnDefine.get()).append(" non-SJH defines");
            }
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

    /** 不记录：隐藏类 / lambda / Mixin & MixinExtras 合成类 / EventBus 动态包装类。 */
    static boolean keep(String internalName) {
        if (internalName.contains("$$Lambda")
                || internalName.contains("/0x")
                || internalName.contains("$Anonymous$")
                || internalName.indexOf('+') >= 0
                || internalName.startsWith("org/spongepowered/asm/synthetic/")) {
            return false;
        }
        if (internalName.startsWith("com/llamalad7/mixinextras/") && internalName.contains("/generated/")) {
            return false;
        }
        int slash = internalName.lastIndexOf('/');
        if (internalName.startsWith("__", slash + 1)) {
            return false;
        }
        int dollar = internalName.lastIndexOf('$');
        if (dollar >= 0 && internalName.length() - dollar - 1 == 32) {
            boolean allHex = true;
            for (int i = dollar + 1; i < internalName.length(); i++) {
                char c = internalName.charAt(i);
                if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                    allHex = false;
                    break;
                }
            }
            if (allHex) {
                return false;
            }
        }
        return true;
    }

    private boolean nestedInTransform() {
        String frame = transformerFrame;
        return StackWalker.getInstance().walk(s -> s.anyMatch(f -> f.getClassName().equals(frame)));
    }

    private boolean inSjhReaderToClass() {
        return StackWalker.getInstance().walk(s -> s.anyMatch(f ->
                SJH_DEFINE_CLASS.equals(f.getClassName()) && SJH_DEFINE_METHOD.equals(f.getMethodName())));
    }

    /**
     * Mixin 的处理器已在 DEFAULT 环境下选好并准备完配置。
     * 通过 {@link ModLauncherBridge#openAndLookup} 访问私有字段，兼容 Java 17 及更高版本的严格模块封装。
     */
    private boolean mixinSelected(ClassLoader loader) {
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
            Object processor = ModLauncherBridge.openAndLookup(owner, transformer.getClass())
                    .unreflectGetter(processorField).invoke(transformer);
            java.lang.reflect.Field envField = processor.getClass().getDeclaredField("currentEnvironment");
            Object procEnv = ModLauncherBridge.openAndLookup(owner, processor.getClass())
                    .unreflectGetter(envField).invoke(processor);
            if (procEnv != defaultEnv) {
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

    private static List<Path> listModJars(Path modsDir) throws IOException {
        if (!Files.isDirectory(modsDir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(modsDir)) {
            return s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .filter(Files::isRegularFile)
                    .sorted()
                    .toList();
        }
    }

    /** mods 目录下 jar 的文件名、大小、修改时间（按名字排序）的 SHA-256，外加 Java 主版本。 */
    static String fingerprint(Path mods) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(("java " + Runtime.version().feature() + "\n").getBytes(StandardCharsets.UTF_8));
            for (Path jar : listModJars(mods)) {
                String line = jar.getFileName() + "|" + Files.size(jar) + "|" + Files.getLastModifiedTime(jar).toMillis() + "\n";
                digest.update(line.getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(digest.digest(), 0, 16);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    static final class PlanRead {
        final String fingerprint;
        final boolean portable;
        final List<String> names;

        PlanRead(String fingerprint, boolean portable, List<String> names) {
            this.fingerprint = fingerprint;
            this.portable = portable;
            this.names = names;
        }
    }

    static PlanRead readPlanWithHeader(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        String fp = null;
        List<String> names = new ArrayList<>();
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            for (String raw : (Iterable<String>) lines::iterator) {
                String line = raw.strip();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (line.startsWith(FINGERPRINT)) {
                    if (fp == null) {
                        fp = line.substring(FINGERPRINT.length()).trim();
                    }
                    continue;
                }
                if (keep(line.replace('.', '/'))) {
                    names.add(line);
                    if (names.size() >= MAX_RECORDED) {
                        break;
                    }
                }
            }
        }
        if (names.isEmpty()) {
            return null;
        }
        boolean portable = fp == null || fp.isEmpty() || "portable".equalsIgnoreCase(fp);
        return new PlanRead(fp, portable, names);
    }

    static List<String> readPlan(Path file) throws IOException {
        PlanRead read = readPlanWithHeader(file);
        return read == null ? null : read.names;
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
