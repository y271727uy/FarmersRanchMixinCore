package com.y271727uy.FRMC.capability.betterfoliagecutting;

import java.lang.reflect.Field;
import me.jellysquid.mods.sodium.client.SodiumClientMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraftforge.fml.ModList;

/** Resolve optional Chloride APIs once, before the chunk workers check individual neighbors. */
public final class ChlorideLeavesSupport {
    private static final boolean CHLORIDE_PRESENT = ModList.get().isLoaded("chloride");
    private static final Class<?> LEGACY_LEAVES = CHLORIDE_PRESENT ? legacyLeaves() : null;

    private ChlorideLeavesSupport() {
    }

    private static Class<?> legacyLeaves() {
        try {
            return Class.forName("me.srrapero720.chloride.api.IGameLeaves", false,
                ChlorideLeavesSupport.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError ignored) {
            // Chloride 2 uses LeavesBlock directly.
            return null;
        }
    }

    public static boolean isOccludingLeaf(Block block) {
        return block instanceof LeavesBlock || (LEGACY_LEAVES != null && LEGACY_LEAVES.isInstance(block));
    }

    public static boolean isLeavesCullingActive() {
        return CHLORIDE_PRESENT && (CullingMode.isAll() || FastLeaves.enabled());
    }

    private static final class CullingMode {
        // The field changed descriptor from LeavesCulling$LeavesCullingMode to
        // LeavesCulling$Mode. Read the live setting so option changes still apply.
        private static final Field MODE = findMode();

        private static Field findMode() {
            try {
                return me.srrapero720.chloride.ChlorideConfig.WorldConfig.class.getField("leavesCulling");
            } catch (NoSuchFieldException | LinkageError ignored) {
                return null;
            }
        }

        static boolean isAll() {
            if (MODE == null) return false;
            try {
                Object mode = MODE.get(me.srrapero720.chloride.ChlorideConfig.world);
                // LESS, HALF and LOT perform depth tests; a neighbor mask alone is insufficient.
                return mode instanceof Enum<?> value && "ALL".equals(value.name());
            } catch (IllegalAccessException | LinkageError ignored) {
                return false;
            }
        }
    }

    private static final class FastLeaves {
        private static final boolean AVAILABLE = ModList.get().isLoaded("embeddium")
            || ModList.get().isLoaded("rubidium");

        static boolean enabled() {
            if (!AVAILABLE) return false;
            try {
                // Same graphics-quality check as Chloride 1.x fastLeaves(), removed in 2.x.
                return !SodiumClientMod.options().quality.leavesQuality
                    .isFancy(Minecraft.getInstance().options.graphicsMode().get());
            } catch (RuntimeException | LinkageError ignored) {
                return false;
            }
        }
    }
}
