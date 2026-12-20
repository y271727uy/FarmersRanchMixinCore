package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.y271727uy.FRMC.integration.embeddium.perf.StorageVersionHolder;
import me.jellysquid.mods.sodium.client.gl.arena.GlBufferSegment;
import me.jellysquid.mods.sodium.client.gl.util.VertexRange;
import me.jellysquid.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SectionRenderDataStorage.class, remap = false)
public abstract class SectionRenderDataStorageVersionMixin implements StorageVersionHolder {
    @Unique
    private int frmc$storageVersion;

    @Override
    public int frmc$getStorageVersion() {
        return this.frmc$storageVersion;
    }

    @Inject(
        method = "setMeshes(ILme/jellysquid/mods/sodium/client/gl/arena/GlBufferSegment;Lme/jellysquid/mods/sodium/client/gl/arena/GlBufferSegment;[Lme/jellysquid/mods/sodium/client/gl/util/VertexRange;)V",
        at = @At("RETURN"),
        require = 0
    )
    private void frmc$bumpOnSetMeshes(
        int sectionIndex,
        GlBufferSegment vertexAlloc,
        GlBufferSegment indexAlloc,
        VertexRange[] ranges,
        CallbackInfo ci
    ) {
        this.frmc$storageVersion++;
    }

    @Inject(method = "removeMeshes(I)V", at = @At("RETURN"), require = 0)
    private void frmc$bumpOnRemoveMeshes(int sectionIndex, CallbackInfo ci) {
        this.frmc$storageVersion++;
    }

    @Inject(method = "removeIndexBuffer(I)V", at = @At("RETURN"), require = 0)
    private void frmc$bumpOnRemoveIndexBuffer(int sectionIndex, CallbackInfo ci) {
        this.frmc$storageVersion++;
    }

    @Inject(
        method = "replaceIndexBuffer(ILme/jellysquid/mods/sodium/client/gl/arena/GlBufferSegment;)V",
        at = @At("RETURN"),
        require = 0
    )
    private void frmc$bumpOnReplaceIndexBuffer(int sectionIndex, GlBufferSegment indexAlloc, CallbackInfo ci) {
        this.frmc$storageVersion++;
    }

    @Inject(method = "onBufferResized()V", at = @At("RETURN"), require = 0)
    private void frmc$bumpOnBufferResized(CallbackInfo ci) {
        this.frmc$storageVersion++;
    }

    @Inject(method = "delete()V", at = @At("RETURN"), require = 0)
    private void frmc$bumpOnDelete(CallbackInfo ci) {
        this.frmc$storageVersion++;
    }
}
