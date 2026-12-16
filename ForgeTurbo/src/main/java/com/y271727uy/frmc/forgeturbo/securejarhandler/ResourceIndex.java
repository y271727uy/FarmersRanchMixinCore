package com.y271727uy.frmc.forgeturbo.securejarhandler;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Function;
import java.util.stream.Stream;

/** Temporary inventory, scoped to an exact SJH view. No archive or stream handles are retained. */
public final class ResourceIndex implements Function<Path, Stream<Path>>, Runnable {
    public static final String KEY = Hooks.PREFIX + "resourceIndex";
    private final Map<FileSystem, Map<String, List<String>>> roots = new IdentityHashMap<>();
    private final LongAdder hits = new LongAdder(), misses = new LongAdder(), paths = new LongAdder();
    private final LongAdder collectNs = new LongAdder();
    private volatile boolean closed;
    private volatile ScheduledExecutorService timer;

    void start() {
        timer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ForgeTurbo-ResourceIndexExpiry");
            t.setDaemon(true);
            t.setContextClassLoader(null);
            return t;
        });
        timer.schedule(this, 5, TimeUnit.MINUTES);
        Hooks.register(KEY, this);
    }

    static final class Inventory {
        private final Set<String> files = new HashSet<>(), dirs = new HashSet<>();
        private final List<String> assets = new ArrayList<>(), data = new ArrayList<>();
        private boolean invalid;

        void add(String name) {
            if (invalid || !(name.startsWith("assets/") || name.startsWith("data/")
                    || name.equals("assets") || name.equals("data"))) return;
            boolean directory = name.endsWith("/");
            String path = directory ? name.substring(0, name.length() - 1) : name;
            for (int i = path.lastIndexOf('/'); i > 0; i = path.lastIndexOf('/', i - 1)) {
                String dir = path.substring(0, i);
                if (!dirs.add(dir)) break;
                if (files.contains(dir)) invalid = true;
            }
            if (directory) {
                dirs.add(path);
                if (files.contains(path)) invalid = true;
            } else if (!files.add(path) || dirs.contains(path) || path.indexOf('/') < 0) {
                invalid = true;
            } else {
                (name.startsWith("assets/") ? assets : data).add(name);
            }
        }
    }

    synchronized void publish(FileSystem fs, Inventory inv, Path jar, java.util.function.BiPredicate<String,String> filter, long elapsed) {
        if (closed || inv.invalid) return;
        long start = System.nanoTime();
        try {
            var visible = new FastJarPackages.PathFilterCheck(jar, filter);
            List<String> a = inv.assets.stream().filter(visible::test).toList();
            List<String> d = inv.data.stream().filter(visible::test).toList();
            roots.put(fs, Map.of("assets", a, "data", d));
            paths.add(a.size() + d.size());
        } catch (RuntimeException ignored) {
            // Unknown filter: leave this view entirely to ModernFix.
        } finally { collectNs.add(elapsed + System.nanoTime() - start); }
    }

    @Override public Stream<Path> apply(Path root) {
        try {
            if (!closed && root != null && root.getNameCount() == 1 && root.getFileSystem().isOpen()) {
                Map<String,List<String>> view;
                synchronized (this) { view = roots.get(root.getFileSystem()); }
                String prefix = root.getFileName().toString();
                List<String> entries = view == null ? null : view.get(prefix);
                if (entries != null && root.toAbsolutePath().equals(root.getFileSystem().getPath("/" + prefix))) {
                    int offset = prefix.length() + 1;
                    hits.increment();
                    return entries.stream().map(n -> root.resolve(n.substring(offset)));
                }
            }
        } catch (RuntimeException ignored) { /* unknown root */ }
        misses.increment();
        return null;
    }

    @Override public synchronized void run() {
        if (closed) return;
        closed = true;
        Hooks.unregister(KEY, this);
        int views = roots.size();
        roots.clear();
        if (timer != null) timer.shutdownNow();
        ForgeTurboCore.log("resourceIndex: views=" + views + ", paths=" + paths.sum() + ", hits=" + hits.sum()
                + ", fallback=" + misses.sum() + ", collectionMs=" + collectNs.sum()/1_000_000);
    }
}
