package com.y271727uy.FRMC.integration.travelerstitles;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server side of the structure titles: every {@link #INTERVAL_TICKS} ticks, and only after the player moved,
 * finds the structures whose pieces (grown by {@link #PIECE_MARGIN}) contain the player and sends the list
 * when it changes. Reads only chunks that are already loaded, never loads or generates one.
 */
public final class StructureTitleTracker {
    private static final int INTERVAL_TICKS = 10;
    /** Blocks around each piece that still count as inside, so streets between village houses count. */
    private static final int PIECE_MARGIN = 6;

    private static final Map<UUID, State> STATES = new HashMap<>();

    private StructureTitleTracker() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % INTERVAL_TICKS != 0) {
            return;
        }
        if (!StructureTitleNetwork.canSend(player)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        if (pos.equals(state.lastPos) && level.dimension() == state.lastDimension) {
            return;
        }
        state.lastPos = pos.immutable();
        state.lastDimension = level.dimension();

        List<StructureTitleNetwork.Entry> entries = find(level, pos);
        if (!entries.equals(state.lastSent)) {
            state.lastSent = entries;
            StructureTitleNetwork.send(player, entries);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    private static List<StructureTitleNetwork.Entry> find(ServerLevel level, BlockPos pos) {
        LevelChunk here = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (here == null || !here.hasAnyStructureReferences()) {
            return List.of();
        }
        Registry<Structure> registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<Found> found = new ArrayList<>(2);
        for (Map.Entry<Structure, LongSet> reference : here.getAllReferences().entrySet()) {
            Structure structure = reference.getKey();
            for (LongIterator it = reference.getValue().iterator(); it.hasNext(); ) {
                long startChunk = it.nextLong();
                LevelChunk startHolder = level.getChunkSource().getChunkNow(
                        ChunkPos.getX(startChunk), ChunkPos.getZ(startChunk));
                if (startHolder == null) {
                    continue;
                }
                StructureStart start = startHolder.getStartForStructure(structure);
                if (start == null || !start.isValid() || !contains(start, pos)) {
                    continue;
                }
                ResourceLocation id = registry.getKey(structure);
                if (id != null) {
                    BoundingBox box = start.getBoundingBox();
                    long volume = (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
                    found.add(new Found(new StructureTitleNetwork.Entry(id, startChunk), volume));
                }
            }
        }
        if (found.isEmpty()) {
            return List.of();
        }
        found.sort(Comparator.comparingLong(Found::volume));
        List<StructureTitleNetwork.Entry> entries = new ArrayList<>(Math.min(found.size(), StructureTitleNetwork.MAX_ENTRIES));
        for (int i = 0; i < found.size() && i < StructureTitleNetwork.MAX_ENTRIES; i++) {
            entries.add(found.get(i).entry());
        }
        return entries;
    }

    private static boolean contains(StructureStart start, BlockPos pos) {
        if (!start.getBoundingBox().inflatedBy(PIECE_MARGIN).isInside(pos)) {
            return false;
        }
        for (StructurePiece piece : start.getPieces()) {
            if (piece.getBoundingBox().inflatedBy(PIECE_MARGIN).isInside(pos)) {
                return true;
            }
        }
        return false;
    }

    private record Found(StructureTitleNetwork.Entry entry, long volume) {
    }

    private static final class State {
        BlockPos lastPos;
        ResourceKey<Level> lastDimension;
        List<StructureTitleNetwork.Entry> lastSent = List.of();
    }
}
