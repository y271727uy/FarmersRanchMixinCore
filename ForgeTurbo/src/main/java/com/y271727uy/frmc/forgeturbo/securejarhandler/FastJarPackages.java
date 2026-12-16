package com.y271727uy.frmc.forgeturbo.securejarhandler;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * {@code cpw.mods.jarhandling.impl.Jar.getPackages()} 的快速路径。
 * <p>
 * 原实现用 {@code Files.walk} 走一遍 UnionFileSystem，每个条目都要经 zipfs 读一次属性（会去读本地文件头里的扩展时间戳），
 * 一个 jar 上千个 class 就是上千次随机读。这里对"单个普通 jar 文件、没有路径过滤器"的情况直接读 zip 中央目录里的条目名，
 * 结果与原实现相同；其余情况（目录、多路径、jarJar 内嵌、条目名不规整）返回 null，交回原实现。
 * <p>
 * FML 给每个 mod jar 都带了路径过滤器（{@code (root, p) -> true}），所以过滤器不能当成放弃的理由：
 * 这里按 UnionFileSystem.testFilter 的同样参数逐个测试每级目录（带结尾 /）和文件本身，目录被拒则其下全部不可见，与 walk 一致。
 * <p>
 * 输入是 Jar 的 {@code filesystem} 字段（UnionFileSystem）；输出 {@code Set<String>} 或 null。
 */
public final class FastJarPackages implements Function<Object, Object> {
    public static final String HOOK_KEY = "forgeturbo.hook.sjh.jarPackages";
    private static final String UNION_PACKAGE = "cpw.mods.niofs.union";

    private final Instrumentation inst;
    private volatile boolean broken;
    private volatile Field basePaths;
    private volatile Method filter;

    final AtomicInteger fast = new AtomicInteger();
    final AtomicInteger fallback = new AtomicInteger();
    final AtomicLong nanos = new AtomicLong();

    public FastJarPackages(Instrumentation inst) {
        this.inst = inst;
    }

    @Override
    public Object apply(Object unionFileSystem) {
        if (broken || unionFileSystem == null) {
            return null;
        }
        long start = System.nanoTime();
        try {
            Set<String> result = packagesOf(unionFileSystem);
            (result != null ? fast : fallback).incrementAndGet();
            return result;
        } catch (Throwable t) {
            broken = true;
            ForgeTurboCore.log("Jar.getPackages fast path disabled after error: " + t);
            return null;
        } finally {
            nanos.addAndGet(System.nanoTime() - start);
        }
    }

    private Set<String> packagesOf(Object fs) throws ReflectiveOperationException {
        bind(fs.getClass());
        Object pathFilter = filter.invoke(fs);
        if (pathFilter != null && !(pathFilter instanceof BiPredicate<?, ?>)) {
            return null;
        }
        List<?> paths = (List<?>) basePaths.get(fs);
        if (paths.size() != 1 || !(paths.get(0) instanceof Path path)) {
            return null;
        }
        if (path.getFileSystem() != FileSystems.getDefault() || !Files.isRegularFile(path)) {
            return null;
        }
        @SuppressWarnings("unchecked")
        BiPredicate<String, String> f = (BiPredicate<String, String>) pathFilter;
        Object hook = System.getProperties().get(ResourceIndex.KEY);
        if (hook instanceof ResourceIndex index && fs instanceof java.nio.file.FileSystem view) {
            return readPackages(path, f, index, view);
        }
        return readPackages(path, f);
    }

    static Set<String> readPackages(Path jar) {
        return readPackages(jar, null);
    }

    /** 与原实现等价：非 META-INF 下、以 .class 结尾的普通文件的父目录，转成点号；根目录的 class 不算。 */
    static Set<String> readPackages(Path jar, BiPredicate<String, String> pathFilter) {
        return readPackages(jar, pathFilter, null, null);
    }

    private static Set<String> readPackages(Path jar, BiPredicate<String,String> pathFilter,
                                            ResourceIndex index, java.nio.file.FileSystem view) {
        ResourceIndex.Inventory inventory = index == null ? null : new ResourceIndex.Inventory();
        long elapsed = 0;
        Set<String> packages = new HashSet<>();
        PathFilterCheck visible = new PathFilterCheck(jar, pathFilter);
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (!isPlain(name)) {
                    return null;
                }
                if (inventory != null) {
                    long before = System.nanoTime();
                    inventory.add(name);
                    elapsed += System.nanoTime() - before;
                }
                if (name.endsWith("/") || !name.endsWith(".class")) {
                    continue;
                }
                int slash = name.lastIndexOf('/');
                if (slash <= 0 || name.startsWith("META-INF/") || !visible.test(name)) {
                    continue;
                }
                packages.add(name.substring(0, slash).replace('/', '.'));
            }
        } catch (Exception e) {
            // 打不开、编码不对等：交回原实现，由它按原样处理或报错
            return null;
        }
        if (inventory != null) index.publish(view, inventory, jar, pathFilter, elapsed);
        return packages;
    }

    /** 模拟 UnionFileSystem.testFilter：zip 内路径去掉开头 /，目录加结尾 /；基路径用 / 分隔、去掉开头 /。 */
    static final class PathFilterCheck {
        private final BiPredicate<String, String> filter;
        private final String base;
        private final Map<String, Boolean> dirs = new HashMap<>();

        PathFilterCheck(Path basePath, BiPredicate<String, String> filter) {
            this.filter = filter;
            String b = basePath.toString().replace('\\', '/');
            this.base = b.length() > 1 && b.startsWith("/") ? b.substring(1) : b;
        }

        /** @param file 规整的条目名（不以 / 开头、不以 / 结尾） */
        boolean test(String file) {
            if (filter == null) {
                return true;
            }
            int slash = file.indexOf('/');
            while (slash > 0) {
                String dir = file.substring(0, slash + 1);
                Boolean ok = dirs.get(dir);
                if (ok == null) {
                    ok = filter.test(dir, base);
                    dirs.put(dir, ok);
                }
                if (!ok) {
                    return false;
                }
                slash = file.indexOf('/', slash + 1);
            }
            return filter.test(file, base);
        }
    }

    /** zipfs 会规范化的名字（绝对路径、空段、. / ..、反斜杠）一律不走快速路径。 */
    private static boolean isPlain(String name) {
        if (name.isEmpty() || name.charAt(0) == '/' || name.indexOf('\\') >= 0 || name.contains("//")) {
            return false;
        }
        int from = 0;
        while (from < name.length()) {
            int end = name.indexOf('/', from);
            if (end < 0) {
                end = name.length();
            }
            int len = end - from;
            if ((len == 1 && name.charAt(from) == '.') || (len == 2 && name.startsWith("..", from))) {
                return false;
            }
            from = end + 1;
        }
        return true;
    }

    private void bind(Class<?> fsClass) throws ReflectiveOperationException {
        if (basePaths != null) {
            return;
        }
        synchronized (this) {
            if (basePaths != null) {
                return;
            }
            Module target = fsClass.getModule();
            Module self = FastJarPackages.class.getModule();
            if (!target.isOpen(UNION_PACKAGE, self)) {
                // SJH 是显式模块，不开放包；只给 ForgeTurbo 自己开这一个包，读私有字段 basepaths
                inst.redefineModule(target, Set.of(), Map.of(), Map.of(UNION_PACKAGE, Set.of(self)), Set.of(), Map.of());
            }
            Field f = fsClass.getDeclaredField("basepaths");
            f.setAccessible(true);
            filter = fsClass.getMethod("getFilesystemFilter");
            basePaths = f;
        }
    }

    String report() {
        return "Jar.getPackages fast path: " + fast.get() + " jars from the zip index, " + fallback.get()
                + " left to SJH (" + nanos.get() / 1_000_000 + " ms total)";
    }
}
