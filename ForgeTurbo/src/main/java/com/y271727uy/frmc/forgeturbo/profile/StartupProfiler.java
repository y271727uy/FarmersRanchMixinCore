package com.y271727uy.frmc.forgeturbo.profile;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import java.lang.instrument.Instrumentation;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/** Per-launch aggregate; the bridge uses only types visible to every module layer. */
public final class StartupProfiler implements Runnable, Function<Object[],Object[]> {
    static final String KEY = "forgeturbo.hook.startupProfile";
    private final Path output;
    private final long start = System.nanoTime();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Map<String,Map<String,Stats>> groups = new TreeMap<>();
    final Set<String> coverage = ConcurrentHashMap.newKeySet();
    private final ThreadLocal<Deque<Span>> stack = ThreadLocal.withInitial(ArrayDeque::new);
    private final Thread shutdown = new Thread(() -> finish("partial: JVM exit"), "ForgeTurbo-ProfileExit");
    private ScheduledExecutorService timer;
    private Instrumentation instrumentation;
    private StartupProfilerPatch transformer;

    StartupProfiler(Path dir) { output = dir.resolve("logs/forgeturbo-startup-profile.txt"); }

    public static void install(Instrumentation inst, Path dir) {
        if (dir == null) return;
        var p = new StartupProfiler(dir);
        if (System.getProperties().putIfAbsent(KEY,p) != null) return;
        try {
            p.instrumentation = inst;
            p.transformer = new StartupProfilerPatch(p);
            boolean late = inst.isRetransformClassesSupported();
            inst.addTransformer(p.transformer, late);
            for (Class<?> type : inst.getAllLoadedClasses()) {
                if (!StartupProfilerPatch.supports(type.getName().replace('.', '/'))) continue;
                p.coverage.add("late: " + type.getName());
                if (late && inst.isModifiableClass(type)) {
                    try { inst.retransformClasses(type); }
                    catch (Exception | LinkageError ex) { p.coverage.add("skipped: " + type.getName()); }
                }
            }
            Runtime.getRuntime().addShutdownHook(p.shutdown);
            p.timer = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r,"ForgeTurbo-ProfileTimeout"); t.setDaemon(true); return t;
            });
            p.timer.schedule(() -> p.finish("partial: timeout"), 5, TimeUnit.MINUTES);
            ForgeTurboCore.log("startupProfile enabled");
        } catch (RuntimeException | LinkageError ex) {
            p.finish("partial: installation failed");
            throw ex;
        }
    }

    private record Span(String group,String label,long since) {}
    private static final class Stats {
        long total, max, calls, failures;
        final Set<Long> threads = new HashSet<>();
        void add(long ns, boolean failed) {
            calls++; total += ns; max = Math.max(max, ns);
            if (failed) failures++;
            threads.add(Thread.currentThread().getId());
        }
    }
    private void sample(Span span,boolean failed) {
        long elapsed = System.nanoTime() - span.since();
        synchronized (this) {
        if (closed.get()) return;
        groups.computeIfAbsent(span.group(), k -> new HashMap<>())
                .computeIfAbsent(span.label(), k -> new Stats()).add(elapsed,failed);
        }
    }
    private static String registry(Object event) {
        try {
            Object key = event.getClass().getMethod("getRegistryKey").invoke(event);
            for (var method : key.getClass().getMethods()) {
                if (method.getParameterCount()==0 && (method.getName().equals("location") || method.getName().equals("m_135782_")))
                    return String.valueOf(method.invoke(key));
            }
            return String.valueOf(key);
        } catch (ReflectiveOperationException | RuntimeException e) { return "unknown"; }
    }
    @Override public Object[] apply(Object[] args) {
        try {
            if (!closed.get()) {
                if (args[0].equals("future")) {
                    if (args[1] instanceof java.util.function.Consumer<?> callback) {
                        @SuppressWarnings("unchecked") var observer = (java.util.function.Consumer<CompletableFuture<?>>) callback;
                        observer.accept((CompletableFuture<?>) args[2]);
                    }
                } else {
                    Object[] data = Arrays.copyOfRange(args, 1, args.length);
                    record((String)args[0],data);
                    if (args[0].equals("reload")) System.arraycopy(data,0,args,1,data.length);
                }
            }
        } catch (Throwable ignored) { coverage.add("sampling error"); }
        return args;
    }

    private Object record(String op,Object[] args) {
        if (closed.get()) return null;
        try {
            if (op.equals("exit") || op.equals("fail")) {
                var frames = stack.get();
                if (!frames.isEmpty()) sample(frames.pop(),op.equals("fail"));
                if (frames.isEmpty()) stack.remove();
                return null;
            }
            if (op.equals("reload")) {
                String name = args[0].getClass().getName();
                String module = args[0].getClass().getModule().getName();
                String id = module == null ? name : module + ":" + name;
                var span = new Span("reload completion (includes waiting)",id,System.nanoTime());
                args[1] = wrap((Executor)args[1],"reload prepare",id);
                args[2] = wrap((Executor)args[2],"reload apply",id);
                args[3] = (java.util.function.Consumer<CompletableFuture<?>>) future -> {
                    try { future.whenComplete((ignored,ex) -> sample(span, ex!=null)); }
                    catch (RuntimeException ignored) { coverage.add("future observation skipped"); }
                };
                return args;
            }
            String label = String.valueOf(args[0]);
            if (op.equals("event")) {
                String event = args[1] == null ? "unknown" : args[1].getClass().getSimpleName();
                op = switch (event) {
                    case "RegisterEvent" -> "register " + registry(args[1]);
                    case "FMLCommonSetupEvent" -> "COMMON_SETUP";
                    case "FMLClientSetupEvent", "FMLDedicatedServerSetupEvent" -> "SIDED_SETUP";
                    default -> "event " + event;
                };
            } else if (op.equals("task")) {
                var parent = stack.get().peek();
                op = "deferred tasks " + (parent == null ? "unknown" : parent.label());
            }
            stack.get().push(new Span(op,label,System.nanoTime()));
        } catch (RuntimeException | LinkageError failure) {
            coverage.add("unattributed " + op);
            if (!op.equals("exit") && !op.equals("fail") && !op.equals("reload"))
                stack.get().push(new Span("unknown",op,System.nanoTime()));
        }
        return null;
    }
    private Executor wrap(Executor delegate,String group,String id) {
        return job -> delegate.execute(() -> {
            if (closed.get()) { job.run(); return; }
            var span = new Span(group,id,System.nanoTime());
            boolean success = false;
            try { job.run(); success = true; }
            finally { sample(span,!success); }
        });
    }
    @Override public void run() { finish("startup finished"); }
    synchronized void finish(String reason) {
        if (!closed.compareAndSet(false,true)) return;
        System.getProperties().remove(KEY,this);
        if (instrumentation != null && transformer != null) instrumentation.removeTransformer(transformer);
        if (timer != null) timer.shutdown();
        try { Runtime.getRuntime().removeShutdownHook(shutdown); } catch (IllegalStateException ignored) { }
        var out = new StringBuilder("ForgeTurbo startup profile: ").append(reason)
                .append("; observed_ms=").append((System.nanoTime()-start)/1000000)
                .append("\nInclusive task times overlap. Do not sum groups. Failures count escaping exceptions.\n");
        for (String target: new TreeSet<>(StartupProfilerPatch.TARGETS)) {
            if (!StartupProfilerPatch.supports(target)) out.append("disabled: ").append(target).append('\n');
            else if (!coverage.contains(target)) out.append("missing: ").append(target).append('\n');
        }
        for (String line:new TreeSet<>(coverage)) out.append(line).append('\n');
        groups.forEach((group,rows) -> {
            long ns = rows.values().stream().mapToLong(s -> s.total).sum();
            out.append(String.format(Locale.ROOT,"%n[%s] total_ms=%.3f entries=%d%n",group,ns/1e6,rows.size()));
            rows.entrySet().stream().sorted(Comparator.<Map.Entry<String,Stats>>comparingLong(e -> e.getValue().total)
                    .reversed().thenComparing(Map.Entry::getKey)).limit(20).forEach(e -> {
                Stats s=e.getValue();
                out.append(String.format(Locale.ROOT,"%s count=%d total_ms=%.3f max_ms=%.3f failures=%d threads=%d%n",
                        e.getKey(),s.calls,s.total/1e6,s.max/1e6,s.failures,s.threads.size()));
            });
        });
        groups.clear();
        try {
            Files.createDirectories(output.getParent()); Files.writeString(output,out);
            ForgeTurboCore.log("startupProfile: " + reason + ", report " + output);
        } catch (Exception ex) { ForgeTurboCore.log("startupProfile: report failed: " + ex); }
    }
}
