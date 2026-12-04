package com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics;

import java.util.HashMap;
import java.util.Map;

/** Mutable aggregates of one maid profiling session; touched only on the server thread. */
final class MaidProfileSession {
    static final String SHAPE_SHORT_FLAT = "same-y <=12";
    /** TLM work targets are usually the block under the crop, one below the maid's feet. */
    static final String SHAPE_SHORT_BELOW = "y-1 <=12";
    static final String SHAPE_SHORT_STEP = "other-y <=12";
    static final String SHAPE_MID = "13-32";
    static final String SHAPE_LONG = ">32";
    static final int REPEAT_WINDOW_TICKS = 20;

    final long startNanos;
    final int maxTicks;
    int ticks;

    final Timing astar = new Timing();
    final Map<String, Timing> astarByCaller = new HashMap<>();
    final Map<String, Timing> astarByFinder = new HashMap<>();
    final Map<String, Timing> astarByShape = new HashMap<>();
    int reached;
    int partial;
    int none;
    long astarNodes;
    int multiTarget;
    int repeats;
    int offThread;

    final Map<String, SearchStats> searches = new HashMap<>();
    final Map<String, BfsStats> otherBfs = new HashMap<>();
    final Map<String, int[]> switches = new HashMap<>();
    int switchSkips;
    long evaluatorCalls;
    final Map<Integer, MaidStats> maids = new HashMap<>();

    /** Work search currently running on the server thread, so its BFS is folded into it. */
    SearchStats currentSearch;
    long currentSearchStart;
    MaidStats currentSearchMaid;

    MaidProfileSession(long startNanos, int maxTicks) {
        this.startNanos = startNanos;
        this.maxTicks = maxTicks;
    }

    /** Advances one server tick; true when the session has run its full length. */
    boolean tick() {
        return ++ticks >= maxTicks;
    }

    MaidStats maid(int id, String label) {
        return maids.computeIfAbsent(id, key -> new MaidStats(label));
    }

    static Timing timing(Map<String, Timing> map, String key) {
        return map.computeIfAbsent(key, k -> new Timing());
    }

    static class Timing {
        int count;
        long totalNanos;
        long maxNanos;

        void add(long nanos) {
            count++;
            totalNanos += nanos;
            maxNanos = Math.max(maxNanos, nanos);
        }
    }

    /** One MaidMoveToBlockTask subclass's searchForDestination calls, BFS step time included. */
    static final class SearchStats extends Timing {
        int found;
        long bfsNanos;
        long expansions;
        int maxExpansions;
        int fullFloods;
    }

    /** BFS runs that did not come from searchForDestination, keyed by the class that built them. */
    static final class BfsStats extends Timing {
        long expansions;
        int maxExpansions;
        int fullFloods;
    }

    static final class MaidStats {
        final String label;
        long pathNanos;
        int astar;
        int searches;
        int switchFailures;
        int failStreak;
        int maxFailStreak;
        int lastFailTick = Integer.MIN_VALUE;
        long lastTarget = Long.MIN_VALUE;
        int lastTargetTick = Integer.MIN_VALUE;

        MaidStats(String label) {
            this.label = label;
        }
    }
}
