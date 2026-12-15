package com.y271727uy.frmc.forgeturbo.fmlloader;

import com.y271727uy.frmc.forgeturbo.hook.Hooks;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * {@code ModDirTransformerDiscoverer.visitFile(Path)} 的前置钩子：返回 true 表示跳过该文件。
 * <p>
 * 原逻辑为了找出提供 {@link #SERVICES} 的 jar，对 mods 目录里每个 jar 都执行 {@code SecureJar.from}
 * （打开 zip 文件系统、遍历整个 jar 计算包列表）。提供这些服务的 jar 只有极少数。
 * <p>
 * 这里只读 zip 中央目录：既没有 {@code META-INF/services/<这四种服务>}，也没有任何 {@code module-info.class}
 * 的 jar，原逻辑不可能从它的模块描述符里找到这些服务（自动模块的 provides 只来自 META-INF/services），
 * 直接跳过；其余一律交还原逻辑。读不了的文件也交还原逻辑，保持原有的报错行为。
 * <p>
 * 第一次调用时并行预检 mods 目录里的所有 jar，之后每次只是查表。
 */
public final class ModDirServicePrecheck implements Predicate<Object> {
    public static final String HOOK_KEY = Hooks.PREFIX + "fml.modDirSkip";

    /** 与 ModDirTransformerDiscoverer.SERVICES 一致（fmlloader 47.4.29）。 */
    static final List<String> SERVICES = List.of(
            "cpw.mods.modlauncher.api.ITransformationService",
            "net.minecraftforge.forgespi.locating.IModLocator",
            "net.minecraftforge.forgespi.locating.IDependencyLocator",
            "net.minecraftforge.fml.loading.ImmediateWindowProvider");

    private final Map<Path, Boolean> skipByJar = new ConcurrentHashMap<>();
    private final Set<Path> seen = ConcurrentHashMap.newKeySet();
    private final AtomicInteger skipped = new AtomicInteger();
    private final AtomicLong hookNanos = new AtomicLong();
    private volatile boolean prefetched;
    private volatile boolean finished;
    private long prefetchNanos;

    @Override
    public boolean test(Object arg) {
        if (finished || !(arg instanceof Path path)) {
            return false;
        }
        long start = System.nanoTime();
        try {
            Path key = path.toAbsolutePath().normalize();
            // Files.walk(modsDir, 1) 第一个交出的就是 mods 目录本身
            prefetch(Files.isDirectory(key) ? key : key.getParent());
            Boolean skip = skipByJar.get(key);
            if (skip == null) {
                return false; // 不是预检过的 jar（目录本身、非 jar 文件等）：交还原逻辑
            }
            seen.add(key);
            if (skip) {
                skipped.incrementAndGet();
            }
            return skip;
        } catch (Throwable t) {
            return false;
        } finally {
            hookNanos.addAndGet(System.nanoTime() - start);
            if (prefetched && !finished && seen.size() >= skipByJar.size()) {
                finish();
            }
        }
    }

    private synchronized void prefetch(Path modsDir) throws IOException {
        if (prefetched) {
            return;
        }
        long start = System.nanoTime();
        try (Stream<Path> list = Files.list(modsDir)) {
            List<Path> jars = list.filter(p -> p.getFileName().toString().endsWith(".jar"))
                    .map(p -> p.toAbsolutePath().normalize())
                    .toList();
            jars.parallelStream().forEach(jar -> skipByJar.put(jar, !mayProvideServices(jar)));
        }
        prefetchNanos = System.nanoTime() - start;
        prefetched = true;
    }

    /** 所有预检过的 jar 都已经被访问：卸下钩子（它是非 String 的系统属性），写统计。 */
    private synchronized void finish() {
        if (finished) {
            return;
        }
        finished = true;
        Hooks.unregister(HOOK_KEY, this);
        Hooks.report("modDirPrecheck", String.format(Locale.ROOT,
                "ModDirTransformerDiscoverer precheck: skipped SecureJar.from for %d of %d jars "
                        + "(prefetch %.1f ms parallel, %.1f ms total in hook)",
                skipped.get(), skipByJar.size(), prefetchNanos / 1e6, hookNanos.get() / 1e6));
    }

    /**
     * 保守判断：只有确定不可能提供 {@link #SERVICES} 时才返回 false。
     * 非常规文件、空文件、读不了的 zip 一律返回 true（交还原逻辑处理/报错）。
     */
    static boolean mayProvideServices(Path jar) {
        try {
            if (!Files.isRegularFile(jar) || Files.size(jar) == 0) {
                return true;
            }
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                for (String service : SERVICES) {
                    if (zip.getEntry("META-INF/services/" + service) != null) {
                        return true;
                    }
                }
                if (zip.getEntry("module-info.class") != null) {
                    return true;
                }
                // 多版本 jar 里的 module-info：META-INF/versions/<N>/module-info.class
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    String name = entries.nextElement().getName();
                    if (name.startsWith("META-INF/versions/") && name.endsWith("/module-info.class")) {
                        return true;
                    }
                }
                return false;
            }
        } catch (IOException | RuntimeException e) {
            return true;
        }
    }
}
