package com.y271727uy.frmc.forgeturbo.fmlloader;

import com.y271727uy.frmc.forgeturbo.hook.Hooks;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;

/**
 * 一个 detectAndSelect 调用只持有一个包装器。JarSelector 0.3.19 在同一线程上
 * 先探测嵌套依赖，再从中选择版本。只复用同一父对象下同一路径的成功结果。
 */
final class JarJarCache implements BiFunction<Object, Path, Optional<?>>, Runnable {
    static final String KEY = Hooks.PREFIX + "fml.jarJarCache";
    private final BiFunction<Object, Path, Optional<?>> load;
    private final Map<Object, Map<Path, Optional<?>>> parents = new IdentityHashMap<>();
    private final long started = System.nanoTime();
    private int calls;
    private int hits;

    JarJarCache(BiFunction<Object, Path, Optional<?>> load) {
        this.load = load;
    }

    @Override
    public Optional<?> apply(Object parent, Path path) {
        calls++;
        var entries = parents.computeIfAbsent(parent, ignored -> new HashMap<>());
        var cached = entries.get(path);
        if (cached != null) {
            hits++;
            return cached;
        }
        var result = load.apply(parent, path);
        if (result.isPresent()) entries.put(path, result);
        return result;
    }

    @Override
    public void run() {
        parents.clear();
        Hooks.report("jarJarCache", "JarJar: reused " + hits + " of " + calls
                + " nested loads, selection " + (System.nanoTime() - started) / 1_000_000 + " ms");
    }
}
