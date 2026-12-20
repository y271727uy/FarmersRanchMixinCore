package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.y271727uy.FRMC.integration.embeddium.perf.IrisShadowStateBridge;
import com.y271727uy.FRMC.integration.embeddium.perf.RegionBatchCache;
import com.y271727uy.FRMC.integration.embeddium.perf.RegionBatchCacheHolder;
import me.jellysquid.mods.sodium.client.gl.device.CommandList;
import me.jellysquid.mods.sodium.client.gl.device.MultiDrawBatch;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import me.jellysquid.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import me.jellysquid.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import me.jellysquid.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import me.jellysquid.mods.sodium.client.render.viewport.CameraTransform;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DefaultChunkRenderer.class, remap = false)
public abstract class DefaultChunkRendererBatchCacheMixin {
    @Shadow
    @Final
    private MultiDrawBatch batch;

    @Unique
    private final long[] frmc$scratchMask = new long[4];
    @Unique
    private RegionBatchCache.CachedBatch frmc$activeCachedBatch;
    @Unique
    private boolean frmc$pendingCacheUpdate;
    @Unique
    private boolean frmc$pendingShadowPass;
    @Unique
    private RenderRegion frmc$pendingRegion;
    @Unique
    private SectionRenderDataStorage frmc$pendingStorage;
    @Unique
    private ChunkRenderList frmc$pendingRenderList;
    @Unique
    private CameraTransform frmc$pendingCamera;
    @Unique
    private TerrainRenderPass frmc$pendingPass;
    @Unique
    private boolean frmc$pendingUseBlockFaceCulling;

    @WrapWithCondition(
        method = "render(Lme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderMatrices;Lme/jellysquid/mods/sodium/client/gl/device/CommandList;Lme/jellysquid/mods/sodium/client/render/chunk/lists/ChunkRenderListIterable;Lme/jellysquid/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;Lme/jellysquid/mods/sodium/client/render/viewport/CameraTransform;)V",
        at = @At(
            value = "INVOKE",
            target = "Lme/jellysquid/mods/sodium/client/render/chunk/DefaultChunkRenderer;fillCommandBuffer(Lme/jellysquid/mods/sodium/client/gl/device/MultiDrawBatch;Lme/jellysquid/mods/sodium/client/render/chunk/region/RenderRegion;Lme/jellysquid/mods/sodium/client/render/chunk/data/SectionRenderDataStorage;Lme/jellysquid/mods/sodium/client/render/chunk/lists/ChunkRenderList;Lme/jellysquid/mods/sodium/client/render/viewport/CameraTransform;Lme/jellysquid/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;Z)V"
        ),
        require = 0
    )
    private boolean frmc$useOrPopulateRegionBatchCache(
        MultiDrawBatch batch,
        RenderRegion region,
        SectionRenderDataStorage storage,
        ChunkRenderList renderList,
        CameraTransform camera,
        TerrainRenderPass pass,
        boolean useBlockFaceCulling
    ) {
        this.frmc$activeCachedBatch = null;
        this.frmc$pendingCacheUpdate = false;
        if (!EmbeddiumPortConfig.renderRegionDrawBatchCache()) {
            ((RegionBatchCacheHolder) region).frmc$clearBatchCache();
            this.frmc$clearPendingContext();
            return true;
        }

        boolean shadowPass = IrisShadowStateBridge.isShadowPassActive();
        RegionBatchCache cache = ((RegionBatchCacheHolder) region).frmc$getOrCreateBatchCache();
        RegionBatchCache.SectionListView listView = (RegionBatchCache.SectionListView) renderList;

        RegionBatchCache.CachedBatch hit = cache.getIfMatch(
            shadowPass, region, storage, listView, camera, pass, useBlockFaceCulling, this.frmc$scratchMask
        );
        if (hit != null) {
            this.frmc$activeCachedBatch = hit;
            this.frmc$clearPendingContext();
            return false;
        }

        this.frmc$pendingCacheUpdate = true;
        this.frmc$pendingShadowPass = shadowPass;
        this.frmc$pendingRegion = region;
        this.frmc$pendingStorage = storage;
        this.frmc$pendingRenderList = renderList;
        this.frmc$pendingCamera = camera;
        this.frmc$pendingPass = pass;
        this.frmc$pendingUseBlockFaceCulling = useBlockFaceCulling;
        return true;
    }

    @Inject(
        method = "render(Lme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderMatrices;Lme/jellysquid/mods/sodium/client/gl/device/CommandList;Lme/jellysquid/mods/sodium/client/render/chunk/lists/ChunkRenderListIterable;Lme/jellysquid/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;Lme/jellysquid/mods/sodium/client/render/viewport/CameraTransform;)V",
        at = @At(
            value = "INVOKE",
            target = "Lme/jellysquid/mods/sodium/client/render/chunk/DefaultChunkRenderer;fillCommandBuffer(Lme/jellysquid/mods/sodium/client/gl/device/MultiDrawBatch;Lme/jellysquid/mods/sodium/client/render/chunk/region/RenderRegion;Lme/jellysquid/mods/sodium/client/render/chunk/data/SectionRenderDataStorage;Lme/jellysquid/mods/sodium/client/render/chunk/lists/ChunkRenderList;Lme/jellysquid/mods/sodium/client/render/viewport/CameraTransform;Lme/jellysquid/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;Z)V",
            shift = At.Shift.AFTER
        ),
        require = 0
    )
    private void frmc$updateRegionBatchCache(
        ChunkRenderMatrices matrices,
        CommandList commandList,
        ChunkRenderListIterable lists,
        TerrainRenderPass pass,
        CameraTransform camera,
        CallbackInfo ci
    ) {
        if (!this.frmc$pendingCacheUpdate) {
            return;
        }
        this.frmc$pendingCacheUpdate = false;
        RenderRegion region = this.frmc$pendingRegion;
        SectionRenderDataStorage storage = this.frmc$pendingStorage;
        ChunkRenderList renderList = this.frmc$pendingRenderList;
        CameraTransform pendingCamera = this.frmc$pendingCamera;
        TerrainRenderPass pendingPass = this.frmc$pendingPass;
        boolean useBlockFaceCulling = this.frmc$pendingUseBlockFaceCulling;
        boolean shadowPass = this.frmc$pendingShadowPass;
        this.frmc$clearPendingContext();

        RegionBatchCache cache = ((RegionBatchCacheHolder) region).frmc$getOrCreateBatchCache();
        cache.update(
            shadowPass,
            region,
            storage,
            (RegionBatchCache.SectionListView) renderList,
            pendingCamera,
            pendingPass,
            useBlockFaceCulling,
            this.batch,
            this.frmc$scratchMask
        );
    }

    @ModifyExpressionValue(
        method = "render(Lme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderMatrices;Lme/jellysquid/mods/sodium/client/gl/device/CommandList;Lme/jellysquid/mods/sodium/client/render/chunk/lists/ChunkRenderListIterable;Lme/jellysquid/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;Lme/jellysquid/mods/sodium/client/render/viewport/CameraTransform;)V",
        at = @At(
            value = "INVOKE",
            target = "Lme/jellysquid/mods/sodium/client/gl/device/MultiDrawBatch;isEmpty()Z"
        ),
        require = 0
    )
    private boolean frmc$checkCachedBatchEmpty(boolean original) {
        RegionBatchCache.CachedBatch cached = this.frmc$activeCachedBatch;
        if (cached != null) {
            boolean empty = cached.isEmpty();
            if (empty) {
                this.frmc$activeCachedBatch = null;
            }
            return empty;
        }
        return original;
    }

    @ModifyExpressionValue(
        method = "render(Lme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderMatrices;Lme/jellysquid/mods/sodium/client/gl/device/CommandList;Lme/jellysquid/mods/sodium/client/render/chunk/lists/ChunkRenderListIterable;Lme/jellysquid/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;Lme/jellysquid/mods/sodium/client/render/viewport/CameraTransform;)V",
        at = @At(
            value = "INVOKE",
            target = "Lme/jellysquid/mods/sodium/client/gl/device/MultiDrawBatch;getIndexBufferSize()I"
        ),
        require = 0
    )
    private int frmc$getCachedBatchIndexBufferSize(int original) {
        RegionBatchCache.CachedBatch cached = this.frmc$activeCachedBatch;
        if (cached != null) {
            return cached.getIndexBufferSize();
        }
        return original;
    }

    @ModifyArg(
        method = "render(Lme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderMatrices;Lme/jellysquid/mods/sodium/client/gl/device/CommandList;Lme/jellysquid/mods/sodium/client/render/chunk/lists/ChunkRenderListIterable;Lme/jellysquid/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;Lme/jellysquid/mods/sodium/client/render/viewport/CameraTransform;)V",
        at = @At(
            value = "INVOKE",
            target = "Lme/jellysquid/mods/sodium/client/render/chunk/DefaultChunkRenderer;executeDrawBatch(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;Lme/jellysquid/mods/sodium/client/gl/tessellation/GlTessellation;Lme/jellysquid/mods/sodium/client/gl/device/MultiDrawBatch;)V"
        ),
        index = 2,
        require = 0
    )
    private MultiDrawBatch frmc$substituteCachedDrawBatch(MultiDrawBatch batch) {
        RegionBatchCache.CachedBatch cached = this.frmc$activeCachedBatch;
        this.frmc$activeCachedBatch = null;
        if (cached != null) {
            return cached.getBatch();
        }
        return batch;
    }

    @Inject(
        method = "render(Lme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderMatrices;Lme/jellysquid/mods/sodium/client/gl/device/CommandList;Lme/jellysquid/mods/sodium/client/render/chunk/lists/ChunkRenderListIterable;Lme/jellysquid/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;Lme/jellysquid/mods/sodium/client/render/viewport/CameraTransform;)V",
        at = @At("RETURN"),
        require = 0
    )
    private void frmc$clearActiveCachedBatch(
        ChunkRenderMatrices matrices,
        CommandList commandList,
        ChunkRenderListIterable lists,
        TerrainRenderPass pass,
        CameraTransform camera,
        CallbackInfo ci
    ) {
        this.frmc$activeCachedBatch = null;
        this.frmc$pendingCacheUpdate = false;
        this.frmc$clearPendingContext();
    }

    @Unique
    private void frmc$clearPendingContext() {
        this.frmc$pendingRegion = null;
        this.frmc$pendingStorage = null;
        this.frmc$pendingRenderList = null;
        this.frmc$pendingCamera = null;
        this.frmc$pendingPass = null;
    }
}
