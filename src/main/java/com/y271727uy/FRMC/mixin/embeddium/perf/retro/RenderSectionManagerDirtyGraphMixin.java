package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
import me.jellysquid.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderSectionManager.class, remap = false)
public abstract class RenderSectionManagerDirtyGraphMixin {
    @Shadow
    private boolean needsUpdate;

    @Unique
    private boolean frmc$prevNeedsUpdate;
    @Unique
    private boolean frmc$graphChanged;
    @Unique
    private boolean frmc$inUploadChunks;

    @Inject(method = "uploadChunks()V", at = @At("HEAD"), require = 0)
    private void frmc$beginUploadTracking(CallbackInfo ci) {
        this.frmc$prevNeedsUpdate = this.needsUpdate;
        this.frmc$graphChanged = false;
        this.frmc$inUploadChunks = true;
    }

    @Inject(
        method = "updateSectionInfo(Lme/jellysquid/mods/sodium/client/render/chunk/RenderSection;Lme/jellysquid/mods/sodium/client/render/chunk/data/BuiltSectionInfo;)V",
        at = @At("HEAD"),
        require = 0
    )
    private void frmc$detectVisibilityChange(RenderSection section, BuiltSectionInfo info, CallbackInfo ci) {
        if (!this.frmc$inUploadChunks || this.frmc$graphChanged) {
            return;
        }
        if (info == null) {
            if (section.isBuilt() || section.getFlags() != 0 || section.getVisibilityData() != 0L) {
                this.frmc$graphChanged = true;
            }
            return;
        }
        if (!section.isBuilt()
            || section.getFlags() != info.flags
            || section.getVisibilityData() != info.visibilityData) {
            this.frmc$graphChanged = true;
        }
    }

    @Inject(method = "uploadChunks()V", at = @At("RETURN"), require = 0)
    private void frmc$endUploadTracking(CallbackInfo ci) {
        if (this.frmc$inUploadChunks
            && EmbeddiumPortConfig.skipUnchangedRenderSectionDirty()
            && !this.frmc$prevNeedsUpdate
            && !this.frmc$graphChanged) {
            this.needsUpdate = false;
        }
        this.frmc$inUploadChunks = false;
    }
}
