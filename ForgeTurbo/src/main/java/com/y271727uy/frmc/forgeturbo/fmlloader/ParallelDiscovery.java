package com.y271727uy.frmc.forgeturbo.fmlloader;

import com.y271727uy.frmc.forgeturbo.hook.Hooks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Stream;

/** 只替换 mods 目录的 map + toList，使用 Forge 原有的 createMod 函数。 */
final class ParallelDiscovery implements BiFunction<Stream<Object>, Function<Object, Object>, List<Object>> {
    static final String KEY = Hooks.PREFIX + "fml.parallelModDiscovery";
    private final int threads;

    ParallelDiscovery(int threads) {
        this.threads = threads;
    }

    @Override
    public List<Object> apply(Stream<Object> stream, Function<Object, Object> mapper) {
        long start = System.nanoTime();
        try (stream) {
            List<Object> paths = stream.toList();
            List<Object> result = scan(paths, mapper, threads);
            Hooks.report("parallelModDiscovery", "ModsFolderLocator: " + paths.size() + " candidates, "
                    + threads + " workers, " + (System.nanoTime() - start) / 1_000_000 + " ms");
            return result;
        } finally {
            Hooks.unregister(KEY, this);
        }
    }

    static <T, R> List<R> scan(List<T> paths, Function<T, R> mapper, int threads) {
        if (threads <= 1 || paths.size() < 2) return paths.stream().map(mapper).toList();
        var pool = Executors.newFixedThreadPool(threads, task -> {
            Thread t = new Thread(task, "ForgeTurbo-discovery");
            t.setDaemon(true);
            return t;
        });
        // 限制提前打开的文件数。按原顺序取结果，失败后不再重复创建 SecureJar。
        var pending = new ArrayDeque<Future<R>>();
        var result = new ArrayList<R>(paths.size());
        boolean interrupted = false;
        try {
            for (T path : paths) {
                pending.add(pool.submit(() -> mapper.apply(path)));
                if (pending.size() >= threads * 2) result.add(pending.remove().get());
            }
            while (!pending.isEmpty()) result.add(pending.remove().get());
            return Collections.unmodifiableList(result);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException ex) throw ex;
            if (cause instanceof Error err) throw err;
            throw new CompletionException(cause);
        } catch (InterruptedException e) {
            interrupted = true;
            throw new CancellationException("Interrupted during Forge mod discovery");
        } finally {
            for (Future<R> task : pending) task.cancel(false);
            pool.shutdown();
            while (!pool.isTerminated()) {
                try {
                    pool.awaitTermination(1, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            if (interrupted) Thread.currentThread().interrupt();
        }
    }
}
