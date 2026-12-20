package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.y271727uy.FRMC.integration.embeddium.perf.RegionBatchCache;
import com.y271727uy.FRMC.integration.embeddium.perf.RegionBatchCacheHolder;
import me.jellysquid.mods.sodium.client.gl.device.CommandList;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderRegion.class, remap = false)
public abstract class RenderRegionBatchCacheMixin implements RegionBatchCacheHolder {
    @Unique
    private RegionBatchCache frmc$batchCache;

    @Override
    public RegionBatchCache frmc$getOrCreateBatchCache() {
        if (this.frmc$batchCache == null) {
            this.frmc$batchCache = new RegionBatchCache();
        }
        return this.frmc$batchCache;
    }

    @Override
    public void frmc$clearBatchCache() {
        if (this.frmc$batchCache != null) {
            this.frmc$batchCache.deleteAll();
            this.frmc$batchCache = null;
        }
    }

    @Inject(method = "delete(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;)V", at = @At("HEAD"), require = 0)
    private void frmc$freeCachedDrawBatches(CommandList commandList, CallbackInfo ci) {
        this.frmc$clearBatchCache();
    }
}
