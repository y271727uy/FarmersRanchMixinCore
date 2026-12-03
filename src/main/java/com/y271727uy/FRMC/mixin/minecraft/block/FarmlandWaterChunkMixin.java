package com.y271727uy.FRMC.mixin.minecraft.block;

import com.y271727uy.FRMC.integration.minecraft.FarmlandWaterCache;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LevelChunk.class)
public abstract class FarmlandWaterChunkMixin implements FarmlandWaterCache {
    @Unique
    private Long2LongOpenHashMap frmc$farmlandWaterSources;

    @Override
    public Long2LongOpenHashMap frmc$farmlandWaterSources(boolean create) {
        if (frmc$farmlandWaterSources == null && create) {
            frmc$farmlandWaterSources = new Long2LongOpenHashMap();
            frmc$farmlandWaterSources.defaultReturnValue(Long.MIN_VALUE);
        }
        return frmc$farmlandWaterSources;
    }
}
