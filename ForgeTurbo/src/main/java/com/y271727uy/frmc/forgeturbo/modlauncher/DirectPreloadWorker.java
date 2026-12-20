package com.y271727uy.frmc.forgeturbo.modlauncher;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

final class DirectPreloadWorker implements Runnable {
    static final char MODULE_GATE_PREFIX = '\u0001';
    static final int MAX_SUPERTYPE_DEPTH = 64;
    static final int MAX_ERRORS = 50;
    private static final long GATE_SCAN_INTERVAL_NANOS = 20_000_000L;

    static final int RUNNING = 0;
    static final int STOP_HOOK = 1;
    static final int STOP_TIME_CAP = 2;
    static final int STOP_LIST_DONE = 3;
    static final int STOP_VM_ERROR = 4;
    static final int STOP_TOO_MANY_ERRORS = 5;
    static final int STOP_STATE_CHANGED = 6;
    static final int STOP_INTERNAL_ERROR = 7;

    private static final String[] STOP_LABELS = {
            "running", "stop hook", "time cap", "list done",
            "VM error", "error limit", "loader state changed", "internal error"
    };

    static final int ADMIT_OK = 0;
    static final int SKIP_JAVA = 1;
    static final int SKIP_SYNTHETIC = 2;
    static final int SKIP_MIXIN = 3;
    static final int SKIP_NEST_HOST = 4;
    static final int SKIP_TRANSFORM = 5;
    static final int SKIP_NOT_IN_LOADER = 6;
    static final int SKIP_MODULE_EXCLUDED = 7;
    static final int SKIP_SIGNED = 8;
    static final int SKIP_MULTI_RELEASE = 9;
    static final int SKIP_INVALID = 10;
    static final int SKIP_NO_BYTES = 11;
    static final int SKIP_BAD_CLASSFILE = 12;
    static final int SKIP_VERSION_OR_ASCII = 13;
    static final int SKIP_FORGE_PLUGIN = 14;
    static final int SKIP_DIST_CLEANER = 15;
    static final int SKIP_ASM_REJECT = 16;
    static final int SKIP_EVENT_SUBCLASS = 17;

    interface Backend {
        Class<?> findLoaded(String binaryName) throws Throwable;

        Object loadingLock(String binaryName) throws Throwable;

        int admitName(String binaryName) throws Throwable;

        byte[] readRawBytes(String binaryName) throws Throwable;

        String[] mixinTargetArray();

        void mergeNestHosts(Set<String> extraNestHosts);

        int maxClassMajor();

        boolean previewEnabled();

        String oppositeDist();

        boolean asmParses(byte[] bytes);

        boolean verifyUnsignedEntry(String binaryName, byte[] bytes) throws Throwable;

        boolean parentAlreadyLoaded(String binaryName) throws Throwable;

        void initiateFromParent(String binaryName) throws Throwable;

        boolean isEventSubclass(Class<?> superClass);

        String pendingModuleGate(String binaryName) throws Throwable;

        boolean isModuleGateReady(String moduleName) throws Throwable;

        void ensurePackageDefined(String binaryName) throws Throwable;

        boolean isInvalidClass(String binaryName);

        boolean stateChanged() throws Throwable;

        boolean recordTrackerBeforeDefine(String binaryName);

        Class<?> defineDirect(String binaryName, byte[] bytes) throws Throwable;
    }

    private static final class IntList {
        int[] items = new int[4];
        int size;

        void add(int v) {
            if (size == items.length) {
                int[] grown = new int[size * 2];
                System.arraycopy(items, 0, grown, 0, size);
                items = grown;
            }
            items[size++] = v;
        }
    }

    final AtomicInteger defined = new AtomicInteger();
    final AtomicInteger alreadyLoaded = new AtomicInteger();
    final AtomicInteger skipped = new AtomicInteger();
    final AtomicInteger stale = new AtomicInteger();
    final AtomicInteger deferred = new AtomicInteger();
    final AtomicInteger released = new AtomicInteger();
    final AtomicInteger superFirst = new AtomicInteger();
    final AtomicInteger errors = new AtomicInteger();
    volatile String firstError;

    private final Backend backend;
    private final String[] plan;
    private final int threads;
    private final long deadlineNanos;
    private final long startNanos;

    private final AtomicInteger cursor = new AtomicInteger();
    private final AtomicInteger workerIdGen = new AtomicInteger();
    private final AtomicInteger liveWorkers = new AtomicInteger();
    private final AtomicInteger stopState = new AtomicInteger(RUNNING);
    private final AtomicLong nextGateScanNanos = new AtomicLong();
    private final ConcurrentHashMap<String, Integer> admitCache = new ConcurrentHashMap<>();

    private final Object deferMonitor = new Object();
    private final HashMap<String, IntList> waitingByGate = new HashMap<>();
    private final ArrayDeque<Integer> readyQueue = new ArrayDeque<>();
    private int waitingCount;
    private volatile boolean mainPassFinished;
    private volatile long doneNanos;

    DirectPreloadWorker(Backend backend, String[] plan, int threads, long deadlineNanos) {
        this.backend = backend;
        this.plan = plan;
        this.threads = Math.max(1, threads);
        this.deadlineNanos = deadlineNanos;
        this.startNanos = System.nanoTime();
    }

    void start() {
        liveWorkers.incrementAndGet();
        spawnThread(0);
    }

    private void spawnThread(int index) {
        Thread t = new Thread(this, "ForgeTurbo-DirectPreload-" + index);
        t.setDaemon(true);
        t.setContextClassLoader(ClassLoader.getPlatformClassLoader());
        t.start();
    }

    void requestStop(int reason) {
        stopState.compareAndSet(RUNNING, reason);
    }

    int stopReasonCode() {
        return stopState.get();
    }

    String stopReasonText() {
        int code = stopState.get();
        return code >= 0 && code < STOP_LABELS.length ? STOP_LABELS[code] : "unknown";
    }

    boolean isFinished() {
        return doneNanos != 0L;
    }

    boolean awaitFinished(long timeoutMillis) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMillis;
        while (!isFinished()) {
            if (System.currentTimeMillis() > end) {
                return false;
            }
            Thread.sleep(5L);
        }
        return true;
    }

    long elapsedMillis() {
        long end = doneNanos != 0L ? doneNanos : System.nanoTime();
        return (end - startNanos) / 1_000_000L;
    }

    int stillDeferredCount() {
        synchronized (deferMonitor) {
            return waitingCount;
        }
    }

    boolean isMostlyStale() {
        return plan.length > 0 && stale.get() * 2 > plan.length;
    }

    String formatStats() {
        return "defined=" + defined.get()
                + ", alreadyLoaded=" + alreadyLoaded.get()
                + ", skipped=" + skipped.get()
                + ", stale=" + stale.get()
                + ", deferred=" + deferred.get() + "/released=" + released.get()
                + ", superFirst=" + superFirst.get()
                + ", errors=" + errors.get()
                + (firstError != null ? " (" + firstError + ")" : "")
                + ", elapsed=" + elapsedMillis() + "ms"
                + ", stop=" + stopReasonText();
    }

    @Override
    public void run() {
        int id = workerIdGen.getAndIncrement();
        try {
            if (id == 0) {
                prepareNestHosts();
                for (int i = 1; i < threads; i++) {
                    liveWorkers.incrementAndGet();
                    spawnThread(i);
                }
            }
            workLoop();
        } catch (VirtualMachineError e) {
            requestStop(STOP_VM_ERROR);
        } catch (Throwable t) {
            requestStop(STOP_INTERNAL_ERROR);
            recordError(null, t);
        } finally {
            if (liveWorkers.decrementAndGet() == 0) {
                doneNanos = System.nanoTime() | 1L;
            }
        }
    }

    private void prepareNestHosts() {
        String[] targets = backend.mixinTargetArray();
        if (targets == null || targets.length == 0) {
            return;
        }
        Set<String> discovered = new HashSet<>();
        for (int i = 0; i < targets.length; i++) {
            if (stopState.get() != RUNNING) {
                return;
            }
            try {
                byte[] bytes = backend.readRawBytes(targets[i]);
                if (bytes != null && bytes.length > 0) {
                    ClassFileInspector cf = ClassFileInspector.inspect(bytes, true, null);
                    if (cf.valid && cf.nestHost != null) {
                        discovered.add(cf.nestHost);
                    }
                }
            } catch (VirtualMachineError e) {
                throw e;
            } catch (Throwable ignored) {
            }
        }
        if (!discovered.isEmpty()) {
            backend.mergeNestHosts(discovered);
        }
    }

    private void workLoop() throws InterruptedException {
        while (stopState.get() == RUNNING) {
            if (System.nanoTime() - deadlineNanos > 0L) {
                requestStop(STOP_TIME_CAP);
                break;
            }
            maybeScanGates();
            int index = nextEntryIndex();
            if (index < 0) {
                synchronized (deferMonitor) {
                    if (mainPassFinished && waitingCount == 0 && readyQueue.isEmpty()) {
                        requestStop(STOP_LIST_DONE);
                        break;
                    }
                }
                Thread.sleep(5L);
                continue;
            }
            String gate = processClass(plan[index], 0);
            if (gate != null) {
                enqueueDeferred(index, gate);
            }
            if (errors.get() >= MAX_ERRORS) {
                requestStop(STOP_TOO_MANY_ERRORS);
                break;
            }
        }
    }

    private int nextEntryIndex() {
        synchronized (deferMonitor) {
            Integer ready = readyQueue.poll();
            if (ready != null) {
                return ready.intValue();
            }
        }
        int idx = cursor.getAndIncrement();
        if (idx < plan.length) {
            return idx;
        }
        mainPassFinished = true;
        return -1;
    }

    private void enqueueDeferred(int index, String gate) {
        deferred.incrementAndGet();
        synchronized (deferMonitor) {
            IntList bucket = waitingByGate.get(gate);
            if (bucket == null) {
                bucket = new IntList();
                waitingByGate.put(gate, bucket);
            }
            bucket.add(index);
            waitingCount++;
        }
    }

    private void maybeScanGates() {
        long now = System.nanoTime();
        long due = nextGateScanNanos.get();
        if (now - due < 0L || !nextGateScanNanos.compareAndSet(due, now + GATE_SCAN_INTERVAL_NANOS)) {
            return;
        }
        List<String> gates;
        synchronized (deferMonitor) {
            if (waitingByGate.isEmpty()) {
                return;
            }
            gates = new ArrayList<>(waitingByGate.keySet());
        }
        List<String> opened = new ArrayList<>();
        for (int i = 0; i < gates.size(); i++) {
            String g = gates.get(i);
            boolean ready;
            try {
                if (g.charAt(0) == MODULE_GATE_PREFIX) {
                    ready = backend.isModuleGateReady(g.substring(1));
                } else {
                    ready = backend.findLoaded(g) != null;
                }
            } catch (VirtualMachineError e) {
                throw e;
            } catch (Throwable t) {
                ready = false;
            }
            if (ready) {
                opened.add(g);
            }
        }
        if (opened.isEmpty()) {
            return;
        }
        int releasedNow = 0;
        synchronized (deferMonitor) {
            for (int i = 0; i < opened.size(); i++) {
                IntList bucket = waitingByGate.remove(opened.get(i));
                if (bucket == null) {
                    continue;
                }
                for (int k = 0; k < bucket.size; k++) {
                    readyQueue.add(Integer.valueOf(bucket.items[k]));
                }
                waitingCount -= bucket.size;
                releasedNow += bucket.size;
            }
        }
        released.addAndGet(releasedNow);
    }

    private int checkAdmit(String name) {
        Integer cached = admitCache.get(name);
        if (cached != null) {
            return cached.intValue();
        }
        int result;
        if (name.startsWith("java.")) {
            result = SKIP_JAVA;
        } else if (isSyntheticClassName(name)) {
            result = SKIP_SYNTHETIC;
        } else {
            try {
                result = backend.admitName(name);
            } catch (VirtualMachineError e) {
                throw e;
            } catch (Throwable t) {
                result = SKIP_MODULE_EXCLUDED;
            }
        }
        admitCache.put(name, Integer.valueOf(result));
        return result;
    }

    String processClass(String name, int depth) {
        try {
            if (backend.findLoaded(name) != null) {
                alreadyLoaded.incrementAndGet();
                return null;
            }
            int admit = checkAdmit(name);
            if (admit != ADMIT_OK) {
                skipped.incrementAndGet();
                if (admit == SKIP_NOT_IN_LOADER) {
                    stale.incrementAndGet();
                }
                return null;
            }

            byte[] bytes = backend.readRawBytes(name);
            if (bytes == null || bytes.length == 0) {
                skipped.incrementAndGet();
                stale.incrementAndGet();
                return null;
            }
            String oppositeDist = backend.oppositeDist();
            ClassFileInspector fast = ClassFileInspector.inspect(bytes, false, oppositeDist);
            if (!fast.valid || !name.equals(fast.binaryName)) {
                skipped.incrementAndGet();
                stale.incrementAndGet();
                return null;
            }
            if (!fast.passesLegacyAsciiCheck()
                    || !fast.passesVersionCheck(backend.maxClassMajor(), backend.previewEnabled())) {
                skipped.incrementAndGet();
                return null;
            }
            if (fast.hasForgePluginTriggers()) {
                skipped.incrementAndGet();
                return null;
            }
            ClassFileInspector detailed = fast.mentionsOnlyIn
                    ? ClassFileInspector.inspect(bytes, true, oppositeDist)
                    : null;
            if (!ClassFileInspector.passesDistCleaner(fast, detailed)) {
                skipped.incrementAndGet();
                return null;
            }
            if (!backend.asmParses(bytes)) {
                skipped.incrementAndGet();
                return null;
            }
            if (!backend.verifyUnsignedEntry(name, bytes)) {
                skipped.incrementAndGet();
                return null;
            }

            String[] supers = fast.directSupertypes();
            for (int i = 0; i < supers.length; i++) {
                String sup = supers[i];
                if (backend.findLoaded(sup) != null) {
                    continue;
                }
                if (sup.startsWith("java.") || backend.parentAlreadyLoaded(sup)) {
                    backend.initiateFromParent(sup);
                    continue;
                }
                if (depth < MAX_SUPERTYPE_DEPTH && checkAdmit(sup) == ADMIT_OK) {
                    String supGate = processClass(sup, depth + 1);
                    if (supGate != null) {
                        return supGate;
                    }
                    if (backend.findLoaded(sup) != null) {
                        superFirst.incrementAndGet();
                        continue;
                    }
                }
                return sup;
            }

            if (fast.superName != null) {
                Class<?> superClass = backend.findLoaded(fast.superName);
                if (superClass != null && backend.isEventSubclass(superClass)) {
                    skipped.incrementAndGet();
                    return null;
                }
            }

            String modGate = backend.pendingModuleGate(name);
            if (modGate != null) {
                return MODULE_GATE_PREFIX + modGate;
            }

            if (backend.stateChanged()) {
                requestStop(STOP_STATE_CHANGED);
                return null;
            }
            if (backend.isInvalidClass(name)) {
                skipped.incrementAndGet();
                return null;
            }
            backend.ensurePackageDefined(name);

            Object lock = backend.loadingLock(name);
            synchronized (lock) {
                if (backend.stateChanged()) {
                    requestStop(STOP_STATE_CHANGED);
                    return null;
                }
                if (backend.findLoaded(name) != null) {
                    alreadyLoaded.incrementAndGet();
                    return null;
                }
                if (!backend.recordTrackerBeforeDefine(name)) {
                    skipped.incrementAndGet();
                    return null;
                }
                backend.defineDirect(name, bytes);
            }
            defined.incrementAndGet();
            return null;
        } catch (VirtualMachineError e) {
            requestStop(STOP_VM_ERROR);
            return null;
        } catch (Throwable t) {
            errors.incrementAndGet();
            stale.incrementAndGet();
            recordError(name, t);
            return null;
        }
    }

    private void recordError(String name, Throwable t) {
        if (firstError == null) {
            firstError = t.getClass().getSimpleName() + (name == null ? "" : " @ " + name);
        }
    }

    static boolean isSyntheticClassName(String dottedName) {
        if (dottedName.indexOf('/') >= 0
                || dottedName.indexOf('+') >= 0
                || dottedName.contains("$$Lambda")
                || dottedName.contains("$Anonymous$")
                || dottedName.startsWith("org.spongepowered.asm.synthetic.")) {
            return true;
        }
        if (dottedName.startsWith("com.llamalad7.mixinextras.") && dottedName.contains(".generated.")) {
            return true;
        }
        int lastDot = dottedName.lastIndexOf('.');
        if (dottedName.startsWith("__", lastDot + 1)) {
            return true;
        }
        int dollar = dottedName.lastIndexOf('$');
        if (dollar >= 0 && dottedName.length() - dollar - 1 == 32) {
            for (int i = dollar + 1; i < dottedName.length(); i++) {
                char c = dottedName.charAt(i);
                if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }
}
