package com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics;

import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfileSession.BfsStats;
import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfileSession.MaidStats;
import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfileSession.SearchStats;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

/**
 * Read-only, command-driven profiler for Touhou Little Maid pathfinding. While no session runs every hook is a
 * single volatile read. It never changes what a maid does; it times vanilla A* searches of maids, the
 * MaidPathFindingBFS reachability floods behind work searches, and MaidNavigationManager ground/water switches.
 * This class names no Touhou Little Maid type, so the vanilla path hook can call it without the mod present.
 */
public final class MaidProfiler {
    public static final int DEFAULT_SECONDS = 60;
    public static final int MAX_SECONDS = 600;
    public static final int REPORT_ROWS = 8;
    private static final ResourceLocation MAID_ID = new ResourceLocation("touhou_little_maid", "maid");
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final StackWalker WALKER = StackWalker.getInstance();
    private static final int MAX_CALLER_FRAMES = 48;
    private static final String TLM = "com.github.tartaricacid.touhoulittlemaid.";

    private static volatile boolean active;
    private static volatile Thread serverThread;
    private static EntityType<?> maidType;
    private static MaidProfileSession session;
    private static List<MaidProfileLines.Line> lastReport;
    private static CommandSourceStack requester;

    private MaidProfiler() {
    }

    public enum StartResult { STARTED, ALREADY_ACTIVE, NO_MAID_TYPE }

    public static StartResult start(int seconds, CommandSourceStack source) {
        if (active) {
            return StartResult.ALREADY_ACTIVE;
        }
        // ForgeRegistries answers unknown keys with the default entry (pig), so check the key first.
        if (!ForgeRegistries.ENTITY_TYPES.containsKey(MAID_ID)) {
            return StartResult.NO_MAID_TYPE;
        }
        int clamped = Math.max(1, Math.min(seconds, MAX_SECONDS));
        maidType = ForgeRegistries.ENTITY_TYPES.getValue(MAID_ID);
        session = new MaidProfileSession(System.nanoTime(), clamped * 20);
        requester = source;
        serverThread = Thread.currentThread();
        active = true;
        return StartResult.STARTED;
    }

    public static boolean stop() {
        if (!active) {
            return false;
        }
        finish();
        return true;
    }

    public static List<MaidProfileLines.Line> lastReport() {
        return lastReport;
    }

    /** Gate for hooks inside Touhou Little Maid classes, which only ever run for maids. */
    public static boolean tracking() {
        return active && Thread.currentThread() == serverThread;
    }

    /** Gate for the shared vanilla A* hook. Off-thread searches are counted but never timed. */
    public static boolean tracksPath(LivingEntity entity) {
        if (!active || entity.getType() != maidType) {
            return false;
        }
        if (Thread.currentThread() != serverThread) {
            MaidProfileSession current = session;
            if (current != null) {
                current.offThread++;
            }
            return false;
        }
        return true;
    }

    public static void recordPath(PathFinder finder, LivingEntity maid, Set<BlockPos> targets, Path path, long nanos) {
        MaidProfileSession s = session;
        if (s == null) {
            return;
        }
        s.astar.add(nanos);
        MaidProfileSession.timing(s.astarByCaller, caller(MaidProfiler::isPathInfrastructure)).add(nanos);
        MaidProfileSession.timing(s.astarByFinder, finder.getClass().getSimpleName()).add(nanos);
        if (path == null) {
            s.none++;
        } else {
            s.astarNodes += path.getNodeCount();
            if (path.canReach()) {
                s.reached++;
            } else {
                s.partial++;
            }
        }
        if (targets.size() > 1) {
            s.multiTarget++;
        }
        MaidStats stats = s.maid(maid.getId(), label(maid));
        stats.pathNanos += nanos;
        stats.astar++;
        BlockPos target = targets.isEmpty() ? null : targets.iterator().next();
        if (target == null) {
            return;
        }
        BlockPos from = maid.blockPosition();
        int dy = target.getY() - from.getY();
        int distance = target.distManhattan(from);
        String shape = distance > 32 ? MaidProfileSession.SHAPE_LONG
                : distance > 12 ? MaidProfileSession.SHAPE_MID
                : dy == 0 ? MaidProfileSession.SHAPE_SHORT_FLAT
                : dy == -1 ? MaidProfileSession.SHAPE_SHORT_BELOW : MaidProfileSession.SHAPE_SHORT_STEP;
        MaidProfileSession.timing(s.astarByShape, shape).add(nanos);
        long key = target.asLong();
        if (targets.size() == 1 && stats.lastTarget == key
                && s.ticks - stats.lastTargetTick <= MaidProfileSession.REPEAT_WINDOW_TICKS) {
            s.repeats++;
        }
        stats.lastTarget = key;
        stats.lastTargetTick = s.ticks;
    }

    /** Called at the start of MaidMoveToBlockTask.searchForDestination; {@code task} names the subclass. */
    public static void enterSearch(Object task, LivingEntity maid) {
        MaidProfileSession s = session;
        if (s == null) {
            return;
        }
        s.currentSearch = s.searches.computeIfAbsent(task.getClass().getSimpleName(), k -> new SearchStats());
        s.currentSearchMaid = s.maid(maid.getId(), label(maid));
        s.currentSearchStart = System.nanoTime();
    }

    public static void exitSearch(boolean found) {
        MaidProfileSession s = session;
        if (s == null || s.currentSearch == null) {
            return;
        }
        long nanos = System.nanoTime() - s.currentSearchStart;
        s.currentSearch.add(nanos);
        if (found) {
            s.currentSearch.found++;
        }
        s.currentSearchMaid.pathNanos += nanos;
        s.currentSearchMaid.searches++;
        s.currentSearch = null;
        s.currentSearchMaid = null;
    }

    /** Owner name for a new MaidPathFindingBFS, or null when it should not be tracked. */
    public static String bfsOwner() {
        if (!tracking()) {
            return null;
        }
        MaidProfileSession s = session;
        if (s != null && s.currentSearch != null) {
            return "";
        }
        return caller(MaidProfiler::isBfsInfrastructure);
    }

    /**
     * Records one finished BFS. An empty owner means it belonged to the running work search, whose wall time
     * already includes it; any other owner is a standalone run (for example MaidBreathAirTask).
     */
    public static void recordBfs(String owner, int expansions, long stepNanos, boolean fullFlood) {
        MaidProfileSession s = session;
        if (s == null || !tracking()) {
            return;
        }
        if (owner.isEmpty() && s.currentSearch != null) {
            SearchStats search = s.currentSearch;
            search.bfsNanos += stepNanos;
            search.expansions += expansions;
            search.maxExpansions = Math.max(search.maxExpansions, expansions);
            if (fullFlood) {
                search.fullFloods++;
            }
            return;
        }
        BfsStats stats = s.otherBfs.computeIfAbsent(owner.isEmpty() ? "?" : owner, k -> new BfsStats());
        stats.add(stepNanos);
        stats.expansions += expansions;
        stats.maxExpansions = Math.max(stats.maxExpansions, expansions);
        if (fullFlood) {
            stats.fullFloods++;
        }
    }

    public static void recordSwitch(LivingEntity maid, String mode, boolean success) {
        MaidProfileSession s = session;
        if (s == null) {
            return;
        }
        s.switches.computeIfAbsent(mode, k -> new int[2])[success ? 0 : 1]++;
        MaidStats stats = s.maid(maid.getId(), label(maid));
        if (success) {
            stats.failStreak = 0;
            return;
        }
        stats.switchFailures++;
        stats.failStreak = stats.lastFailTick == s.ticks - 1 ? stats.failStreak + 1
                : stats.lastFailTick == s.ticks ? stats.failStreak : 1;
        stats.lastFailTick = s.ticks;
        stats.maxFailStreak = Math.max(stats.maxFailStreak, stats.failStreak);
    }

    /** Counts a ground/water switch that FRMC's cooldown skipped instead of running another A*. */
    public static void countSwitchSkip() {
        MaidProfileSession s = session;
        if (s != null) {
            s.switchSkips++;
        }
    }

    public static void countEvaluation() {
        MaidProfileSession s = session;
        if (s != null && Thread.currentThread() == serverThread) {
            s.evaluatorCalls++;
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && active && session != null && session.tick()) {
            finish();
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        active = false;
        session = null;
        requester = null;
        serverThread = null;
    }

    private static void finish() {
        active = false;
        MaidProfileSession finished = session;
        session = null;
        serverThread = null;
        if (finished == null) {
            return;
        }
        lastReport = MaidProfileLines.of(finished, System.nanoTime(), REPORT_ROWS);
        for (MaidProfileLines.Line line : lastReport) {
            LOGGER.info(line.format());
        }
        CommandSourceStack source = requester;
        requester = null;
        if (source != null) {
            try {
                MaidProfilerCommands.send(source, lastReport);
            } catch (RuntimeException ignored) {
                // The requester may have disconnected; the report is still in the log and /report.
            }
        }
    }

    private static String label(LivingEntity maid) {
        // getName() is an untranslated model key on a server; only a custom name is worth printing.
        String name = maid.hasCustomName() && maid.getCustomName() != null ? maid.getCustomName().getString() + " " : "";
        return name + "#" + maid.getId()
                + " @ " + maid.getBlockX() + "," + maid.getBlockY() + "," + maid.getBlockZ();
    }

    /** The first frame that is not plumbing names who asked, for example MoveToTargetSink or MaidBreathAirTask. */
    private static String caller(Predicate<String> infrastructure) {
        Optional<String> found = WALKER.walk(frames -> frames
                .limit(MAX_CALLER_FRAMES)
                .map(StackWalker.StackFrame::getClassName)
                .filter(name -> !infrastructure.test(name))
                .findFirst());
        return found.map(MaidProfiler::simpleName).orElse("<other>");
    }

    private static boolean isCommonInfrastructure(String className) {
        return className.startsWith("java.") || className.startsWith("jdk.")
                || className.startsWith("com.llamalad7.mixinextras.")
                || className.startsWith("com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.")
                || className.startsWith("com.y271727uy.FRMC.capability.villager.diagnostics.");
    }

    private static boolean isPathInfrastructure(String className) {
        return isCommonInfrastructure(className)
                || className.startsWith("net.minecraft.world.entity.ai.navigation.")
                || className.startsWith("net.minecraft.world.level.pathfinder.")
                || className.startsWith(TLM + "entity.ai.navigation.")
                || className.startsWith(TLM + "entity.ai.path.")
                // EntityMaid.canPathReach wraps createPath; skip it so the task that asked is named.
                || className.equals(TLM + "entity.passive.EntityMaid");
    }

    private static boolean isBfsInfrastructure(String className) {
        return isCommonInfrastructure(className) || className.equals(TLM + "entity.passive.MaidPathFindingBFS");
    }

    private static String simpleName(String className) {
        String name = className.substring(className.lastIndexOf('.') + 1);
        int lambda = name.indexOf("$$Lambda");
        return lambda >= 0 ? name.substring(0, lambda) : name;
    }
}
