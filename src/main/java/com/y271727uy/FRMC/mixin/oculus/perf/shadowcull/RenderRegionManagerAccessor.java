package com.y271727uy.FRMC.mixin.oculus.perf.shadowcull;

import it.unimi.dsi.fastutil.longs.Long2ReferenceOpenHashMap;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = RenderRegionManager.class, remap = false)
public interface RenderRegionManagerAccessor {
    @Accessor("regions")
    Long2ReferenceOpenHashMap<RenderRegion> frmc$getRegions();
}
