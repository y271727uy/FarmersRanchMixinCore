package com.y271727uy.FRMC.capability.entity.manager.entityactivity;

import com.y271727uy.FRMC.capability.entity.manager.districtpressure.ChunkMobPressureTracker;
import com.y271727uy.FRMC.capability.entity.manager.mobspawnclean.EntityOverloadCleanupManager;
import com.y271727uy.FRMC.capability.entity.manager.village.VillagerFreezeManager;
import com.y271727uy.FRMC.capability.entity.manager.yaxisfreeze.YAxisFreezeManager;
import com.y271727uy.FRMC.config.EntityActivityConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Tracks server Mobs and decides whether their AI can sleep. */
public final class EntityActivityManager {
    private static final Map<ServerLevel, Set<Mob>> TRACKED = new HashMap<>();
    private static final Set<Mob> SLEEPING = Collections.newSetFromMap(new HashMap<>());
    private static final Set<Mob> THROTTLED = Collections.newSetFromMap(new HashMap<>());
    private static final Map<Mob, Long> HIDDEN_SINCE_TICK = new HashMap<>();
    private static int evaluationCountdown;

    private EntityActivityManager() {
    }

    public static boolean isSleeping(Mob mob) {
        return SLEEPING.contains(mob) || VillagerFreezeManager.isFrozen(mob);
    }

    public static boolean isThrottled(Mob mob) {
        return THROTTLED.contains(mob);
    }

    /**
     * Hidden, not yet throttled, in a protected pressured chunk. These keep full AI
     * through the hidden grace window and become throttled on the next evaluation.
     */
    public static boolean isPendingThrottle(Mob mob, List<ServerPlayer> players) {
        return pendingAction(mob, players) == PendingAction.THROTTLE;
    }

    /**
     * Hidden, not yet sleeping, outside the protection area. These keep full AI
     * through the hidden grace window and become frozen on the next evaluation.
     */
    public static boolean isPendingSleep(Mob mob, List<ServerPlayer> players) {
        return pendingAction(mob, players) == PendingAction.SLEEP;
    }

    /**
     * Fully sleeping Mobs skip every AI step. Protected, hidden Mobs in a pressured chunk only
     * skip one distributed step out of five, preserving an average 80% AI frequency.
     */
    public static boolean shouldSkipAiStep(Mob mob) {
        if (SLEEPING.contains(mob) || YAxisFreezeManager.isFrozen(mob) || VillagerFreezeManager.isFrozen(mob)) {
            return true;
        }
        return THROTTLED.contains(mob) && Math.floorMod(mob.tickCount + mob.getId(), 5) == 0;
    }

    public static void wake(Mob mob) {
        restoreFullAi(mob);
        HIDDEN_SINCE_TICK.remove(mob);
        YAxisFreezeManager.wake(mob);
        VillagerFreezeManager.wake(mob);
    }

    /**
     * Rebuilds chunk pressure from currently tracked mobs without running AI sleep.
     * Block checking can call this even when entity-activity evaluation is disabled or paused.
     */
    public static void refreshPressureNow() {
        for (var levelEntry : TRACKED.entrySet()) {
            ChunkMobPressureTracker.refresh(levelEntry.getKey(), levelEntry.getValue());
        }
    }

    private static void restoreFullAi(Mob mob) {
        SLEEPING.remove(mob);
        THROTTLED.remove(mob);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        TRACKED.computeIfAbsent(level, ignored -> new HashSet<>()).add(mob);
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        Set<Mob> tracked = TRACKED.get(level);
        if (tracked != null) {
            tracked.remove(mob);
        }
        wake(mob);
    }

    /**
     * 世界状态的统一清理入口。停服时实体不会被卸载，{@code EntityLeaveLevelEvent} 不触发，
     * 这些表会把整套已关闭的世界一直留在内存里。重新进世界时 {@code EntityJoinLevelEvent} 会重新填满 TRACKED。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServerStopped(ServerStoppedEvent event) {
        TRACKED.clear();
        SLEEPING.clear();
        THROTTLED.clear();
        HIDDEN_SINCE_TICK.clear();
        YAxisFreezeManager.clear();
        VillagerFreezeManager.resetForServerStop();
        ChunkMobPressureTracker.clear();
        EntityOverloadCleanupManager.clear();
        evaluationCountdown = 0;
    }

    /** 单独卸载某个维度时只去掉属于它的状态。世界关闭时实体同样不会经过 EntityLeaveLevelEvent，所以按实体的表也要筛掉。 */
    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            TRACKED.remove(level);
            SLEEPING.removeIf(mob -> mob.level() == level);
            THROTTLED.removeIf(mob -> mob.level() == level);
            HIDDEN_SINCE_TICK.keySet().removeIf(mob -> mob.level() == level);
            YAxisFreezeManager.forgetLevel(level);
            VillagerFreezeManager.forgetLevel(level);
            ChunkMobPressureTracker.remove(level);
            EntityOverloadCleanupManager.remove(level);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!EntityActivityConfig.enabled()) {
            SLEEPING.clear();
            THROTTLED.clear();
            HIDDEN_SINCE_TICK.clear();
            YAxisFreezeManager.clear();
            VillagerFreezeManager.clear();
            return;
        }
        VillagerFreezeManager.tickRelease();
        if (evaluationCountdown > 0) {
            evaluationCountdown--;
            return;
        }
        evaluationCountdown = EntityActivityConfig.evaluationIntervalTicks() - 1;
        evaluateAll();
    }

    private static void evaluateAll() {
        for (var levelEntry : TRACKED.entrySet()) {
            ServerLevel level = levelEntry.getKey();
            List<ServerPlayer> players = activePlayers(level);
            ChunkMobPressureTracker.refresh(level, levelEntry.getValue());
            VillagerFreezeManager.updatePressure(level.getServer());
            var iterator = levelEntry.getValue().iterator();
            while (iterator.hasNext()) {
                Mob mob = iterator.next();
                if (mob.isRemoved() || mob.level() != level) {
                    iterator.remove();
                    wake(mob);
                    continue;
                }
                if (VillagerFreezeManager.manages(mob)) {
                    // Vanilla villagers follow their own rules; none of the generic states may linger on them.
                    restoreFullAi(mob);
                    HIDDEN_SINCE_TICK.remove(mob);
                    YAxisFreezeManager.wake(mob);
                    VillagerFreezeManager.evaluate(level, mob, players);
                    continue;
                }
                if (YAxisFreezeManager.update(mob, players)) {
                    SLEEPING.remove(mob);
                    THROTTLED.remove(mob);
                    continue;
                }
                if (!isHiddenFromAll(mob, players)) {
                    wake(mob);
                    continue;
                }

                long hiddenSince = HIDDEN_SINCE_TICK.computeIfAbsent(mob, ignored -> level.getGameTime());
                if (level.getGameTime() - hiddenSince < EntityActivityConfig.hiddenGraceTicks()) {
                    restoreFullAi(mob);
                    continue;
                }

                if (isInProtectionArea(mob, players)) {
                    restoreFullAi(mob);
                    if (ChunkMobPressureTracker.totalMobs(level, mob.chunkPosition().toLong())
                            >= EntityActivityConfig.protectedChunkPressureThreshold()) {
                        THROTTLED.add(mob);
                    }
                } else {
                    mob.getNavigation().stop();
                    THROTTLED.remove(mob);
                    if (SLEEPING.add(mob)) {
                        MobFreeze.haltInputs(mob);
                    }
                }
            }
            EntityOverloadCleanupManager.evaluate(level, players);
        }
    }

    /** Used by the overload cleaner after this evaluation establishes the current hidden duration. */
    public static boolean isCleanupEligible(Mob mob, List<ServerPlayer> players) {
        Long hiddenSince = HIDDEN_SINCE_TICK.get(mob);
        return hiddenSince != null
                && mob.level() instanceof ServerLevel level
                && level.getGameTime() - hiddenSince >= EntityActivityConfig.hiddenGraceTicks()
                && isHiddenFromAll(mob, players)
                && !isInProtectionArea(mob, players);
    }

    private static boolean isHiddenFromAll(Mob mob, List<ServerPlayer> players) {
        return !mob.isNoAi() && !players.isEmpty()
                && EntityVisibilityPolicy.isHiddenFromAll(players, mob.getId());
    }

    public static List<ServerPlayer> activePlayers(ServerLevel level) {
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator()) {
                players.add(player);
            }
        }
        return players;
    }

    private enum PendingAction {
        NONE,
        SLEEP,
        THROTTLE
    }

    private static PendingAction pendingAction(Mob mob, List<ServerPlayer> players) {
        if (mob == null || SLEEPING.contains(mob) || THROTTLED.contains(mob)) {
            return PendingAction.NONE;
        }
        if (!(mob.level() instanceof ServerLevel level) || !HIDDEN_SINCE_TICK.containsKey(mob)
                || players == null || !isHiddenFromAll(mob, players)) {
            return PendingAction.NONE;
        }
        if (isInProtectionArea(mob, players)) {
            if (ChunkMobPressureTracker.totalMobs(level, mob.chunkPosition().toLong())
                    >= EntityActivityConfig.protectedChunkPressureThreshold()) {
                return PendingAction.THROTTLE;
            }
            return PendingAction.NONE;
        }
        return PendingAction.SLEEP;
    }

    private static boolean isInProtectionArea(Mob mob, List<ServerPlayer> players) {
        int protectionChunks = EntityActivityConfig.protectionChunks();
        int mobChunkX = mob.chunkPosition().x;
        int mobChunkZ = mob.chunkPosition().z;
        for (ServerPlayer player : players) {
            if (Math.abs(mobChunkX - player.chunkPosition().x) <= protectionChunks
                    && Math.abs(mobChunkZ - player.chunkPosition().z) <= protectionChunks) {
                return true;
            }
        }
        return false;
    }
}
