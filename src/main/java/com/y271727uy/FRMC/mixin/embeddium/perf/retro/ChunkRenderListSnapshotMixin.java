package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.y271727uy.FRMC.integration.embeddium.perf.RegionBatchCache;
import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = ChunkRenderList.class, remap = false)
public abstract class ChunkRenderListSnapshotMixin implements RegionBatchCache.SectionListView {
    @Shadow
    @Final
    private byte[] sectionsWithGeometry;
    @Shadow
    private int sectionsWithGeometryCount;

    @Override
    public int frmc$getGeometrySectionCount() {
        return this.sectionsWithGeometryCount;
    }

    @Override
    public byte[] frmc$getGeometrySections() {
        return this.sectionsWithGeometry;
    }
}
