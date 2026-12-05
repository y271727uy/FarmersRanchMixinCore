package com.y271727uy.FRMC.integration.chloride;

import com.y271727uy.FRMC.FRMCMod;
import com.y271727uy.FRMC.network.EntityActivityNetwork;
import it.unimi.dsi.fastutil.ints.Int2BooleanMap;
import it.unimi.dsi.fastutil.ints.Int2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/**
 * Collects Chloride's final render decisions and sends only visibility changes.
 *
 * <p>observe / observeYAxis 每帧对每个实体各调用一次，只在渲染线程使用：模组是否加载只查一次，
 * 状态表用 fastutil 原始类型表（不装箱），状态没变时只做一次查表。实体离开客户端世界时移除其记录，表不会无限增长。
 */
@Mod.EventBusSubscriber(modid = FRMCMod.MODID, value = Dist.CLIENT)
public final class ChlorideVisibilityBridge {
    private static final int MAX_DELTAS_PER_PACKET = 128;
    private static final int BACKGROUND_FLUSH_INTERVAL_TICKS = 5;
    private static final byte UNKNOWN = -1;

    private static final StateTable VISIBILITY = new StateTable();
    private static final StateTable DISTANCE = new StateTable();
    private static int flushCooldown;
    private static Boolean chlorideLoaded;

    private ChlorideVisibilityBridge() {
    }

    private static boolean chlorideLoaded() {
        Boolean loaded = chlorideLoaded;
        if (loaded == null) {
            loaded = ModList.get().isLoaded("chloride");
            chlorideLoaded = loaded;
        }
        return loaded;
    }

    public static void observe(Entity entity, boolean visible) {
        if (accept(entity)) {
            VISIBILITY.record(entity.getId(), visible);
        }
    }

    /** Receives only Chloride's configured entity-distance result (including Y distance). */
    public static void observeYAxis(Entity entity, boolean inRange) {
        if (accept(entity)) {
            DISTANCE.record(entity.getId(), inRange);
        }
    }

    private static boolean accept(Entity entity) {
        if (!chlorideLoaded()) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player != null && minecraft.level != null && entity != minecraft.player
                && entity.level() == minecraft.level;
    }

    private static void reset() {
        VISIBILITY.clear();
        DISTANCE.clear();
        flushCooldown = 0;
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        reset();
        boolean hasChloride = chlorideLoaded();
        EntityActivityNetwork.CHANNEL.sendToServer(
                new EntityActivityNetwork.ClientCapabilitiesPacket(
                        EntityActivityNetwork.CLIENT_PROTOCOL_VERSION, hasChloride, hasChloride));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    /** 实体离开客户端世界：丢掉它的记录（实体 id 不会复用，留着只会让表越来越大）。 */
    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            int id = event.getEntity().getId();
            VISIBILITY.forget(id);
            DISTANCE.forget(id);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || (VISIBILITY.pending.isEmpty() && DISTANCE.pending.isEmpty())) {
            return;
        }
        boolean hasWakeup = VISIBILITY.pendingWakeup || DISTANCE.pendingWakeup;
        if (!hasWakeup && flushCooldown > 0) {
            flushCooldown--;
            return;
        }
        if (!VISIBILITY.pending.isEmpty()) {
            EntityActivityNetwork.CHANNEL.sendToServer(
                    new EntityActivityNetwork.EntityVisibilityBatchPacket(VISIBILITY.drain()));
        }
        if (!DISTANCE.pending.isEmpty()) {
            EntityActivityNetwork.CHANNEL.sendToServer(
                    new EntityActivityNetwork.EntityDistanceBatchPacket(DISTANCE.drain()));
        }
        flushCooldown = BACKGROUND_FLUSH_INTERVAL_TICKS - 1;
    }

    /** 每个实体上次的状态 + 待发送的变化。 */
    private static final class StateTable {
        final Int2ByteOpenHashMap last = new Int2ByteOpenHashMap();
        final Int2BooleanOpenHashMap pending = new Int2BooleanOpenHashMap();
        /** 待发送里是否有 true（醒来要立即发送）；只会被 drain 清掉，偶尔多发一次无害。 */
        boolean pendingWakeup;

        StateTable() {
            last.defaultReturnValue(UNKNOWN);
        }

        void record(int id, boolean state) {
            byte value = state ? (byte) 1 : (byte) 0;
            if (last.put(id, value) != value) {
                pending.put(id, state);
                if (state) {
                    pendingWakeup = true;
                }
            }
        }

        void forget(int id) {
            last.remove(id);
            pending.remove(id);
        }

        long[] drain() {
            long[] states = new long[Math.min(pending.size(), MAX_DELTAS_PER_PACKET)];
            int count = 0;
            ObjectIterator<Int2BooleanMap.Entry> iterator = pending.int2BooleanEntrySet().fastIterator();
            while (iterator.hasNext() && count < states.length) {
                Int2BooleanMap.Entry entry = iterator.next();
                states[count++] = ((long) entry.getIntKey() << 1) | (entry.getBooleanValue() ? 1L : 0L);
                iterator.remove();
            }
            pendingWakeup = false;
            for (boolean value : pending.values()) {
                if (value) {
                    pendingWakeup = true;
                    break;
                }
            }
            return states;
        }

        void clear() {
            last.clear();
            pending.clear();
            pendingWakeup = false;
        }
    }
}
