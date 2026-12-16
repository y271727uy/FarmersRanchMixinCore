package com.y271727uy.frmc.forgeturbo.mixin;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Function;

/** A snapshot of prepared configs, keyed by processor identity. Never store transformed classes. */
final class MixinTargetIndex implements Function<Object[], Object[]>, Runnable {
    static final String KEY = Hooks.PREFIX + "mixinTargetIndex";
    private final Map<Object, Snapshot> snapshots = new IdentityHashMap<>();
    private final Set<ClassLoader> supported = Collections.newSetFromMap(new IdentityHashMap<>());
    private long queries, full, candidates, builds, buildNs, invalidations, fallback;
    private boolean closed;
    Runnable cleanup = () -> {};

    private static final class Prefix {
        final Map<Character, Prefix> children = new HashMap<>();
        boolean terminal;
        void add(String name) {
            Prefix p = this;
            for (int i = 0; i < name.length(); i++) p = p.children.computeIfAbsent(name.charAt(i), k -> new Prefix());
            if (!name.isEmpty()) p.terminal = true;
        }
        boolean matches(String name) {
            Prefix p = this;
            for (int i = 0; i < name.length(); i++) {
                p = p.children.get(name.charAt(i));
                if (p == null) return false;
                if (p.terminal) return true;
            }
            return false;
        }
    }

    static final class Snapshot {
        final List<?> source;
        final int size;
        final Prefix packages = new Prefix();
        final Map<String, List<Object>> targets = new HashMap<>();

        Snapshot(List<?> configs, Class<?> api) throws ReflectiveOperationException {
            source = configs;
            size = configs.size();
            Method prefix = api.getMethod("getMixinPackage");
            Method keys = api.getMethod("getTargets");
            for (Object config : configs) {
                packages.add((String) prefix.invoke(config));
                for (Object name : (Set<?>) keys.invoke(config)) {
                    targets.computeIfAbsent((String) name, k -> new ArrayList<>()).add(config);
                }
            }
        }

        List<?> lookup(String name, boolean packageCheck) {
            // Preserve longest-prefix selection, equal-length ties and illegal-class diagnostics.
            if (packageCheck) return packages.matches(name) ? source : List.of();
            return targets.getOrDefault(name, List.of());
        }
    }

    synchronized void support(ClassLoader loader) {
        if (!closed) supported.add(loader);
    }

    // args[0] is always the original list unless a complete lookup succeeds.
    @Override public synchronized Object[] apply(Object[] args) {
        if (closed) return args;
        try {
            if (args.length == 0) {
                if (!snapshots.isEmpty()) invalidations++;
                snapshots.clear();
                return args;
            }
            List<?> configs = (List<?>) args[0];
            Object processor = args[1];
            ClassLoader loader = processor.getClass().getClassLoader();
            if (Boolean.TRUE.equals(args[4]) || configs.isEmpty() || !supported.contains(loader)) {
                fallback++;
                return args;
            }
            Snapshot index = snapshots.get(processor);
            if (index == null || index.source != configs || index.size != configs.size()) {
                long start = System.nanoTime();
                Class<?> api = Class.forName("org.spongepowered.asm.mixin.extensibility.IMixinConfig", false, loader);
                index = new Snapshot(configs, api);
                snapshots.put(processor, index);
                buildNs += System.nanoTime() - start;
                builds++;
            }
            List<?> result = index.lookup((String) args[2], Boolean.TRUE.equals(args[3]));
            queries++;
            full += configs.size();
            candidates += result.size();
            args[0] = result;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            snapshots.clear();
            supported.clear();
            fallback++;
        }
        return args;
    }

    @Override public void run() {
        synchronized (this) {
            if (closed) return;
            closed = true;
            snapshots.clear();
            supported.clear();
        }
        Hooks.unregister(KEY, this);
        cleanup.run();
        ForgeTurboCore.log("mixinTargetIndex: queries=" + queries + ", candidates=" + candidates + "/" + full
                + ", builds=" + builds + ", build_us=" + buildNs / 1000 + ", invalidations=" + invalidations
                + ", fallback=" + fallback);
    }
}
