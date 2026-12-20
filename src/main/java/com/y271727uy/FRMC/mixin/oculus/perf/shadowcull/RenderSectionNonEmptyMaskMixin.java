package com.y271727uy.FRMC.mixin.oculus.perf.shadowcull;

import com.y271727uy.FRMC.integration.oculus.perf.ShadowRegionMaskAccess;
import com.y271727uy.FRMC.integration.oculus.perf.ShadowRegionMaskVersion;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderSection.class, priority = 1100, remap = false)
public abstract class RenderSectionNonEmptyMaskMixin {
    @Shadow
    @Final
    private RenderRegion region;

    @Shadow
    @Final
    private int sectionIndex;

    @Shadow
    private int flags;

    @Inject(method = "setInfo(Lme/jellysquid/mods/sodium/client/render/chunk/data/BuiltSectionInfo;)V", at = @At("TAIL"), require = 0)
    private void frmc$updateRegionMaskOnSetInfo(BuiltSectionInfo info, CallbackInfo ci) {
        if (this.region instanceof ShadowRegionMaskAccess mask) {
            mask.frmc$setNonEmptyBit(this.sectionIndex, this.flags != 0);
        }
        ShadowRegionMaskVersion.bump();
    }

    @Inject(method = "delete()V", at = @At("TAIL"), require = 0)
    private void frmc$clearRegionMaskOnDelete(CallbackInfo ci) {
        if (this.region instanceof ShadowRegionMaskAccess mask) {
            mask.frmc$setNonEmptyBit(this.sectionIndex, false);
        }
        ShadowRegionMaskVersion.bump();
    }
}
