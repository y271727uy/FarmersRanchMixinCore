package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import me.jellysquid.mods.sodium.client.model.quad.BakedQuadView;
import me.jellysquid.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import me.jellysquid.mods.sodium.client.util.ModelQuadUtil;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BakedQuad.class, priority = 1100)
public abstract class BakedQuadNormalFaceMixin {
    @Unique
    private ModelQuadFacing frmc$cachedNormalFace;

    @Dynamic("Injected by Embeddium BakedQuadMixin")
    @ModifyReturnValue(
        method = "getNormalFace()Lme/jellysquid/mods/sodium/client/model/quad/properties/ModelQuadFacing;",
        at = @At("RETURN"),
        remap = false,
        require = 0
    )
    private ModelQuadFacing frmc$computeMissingNormalFace(ModelQuadFacing original) {
        if (original != null || !EmbeddiumPortConfig.glSyncAndMemorySafetyFixes()) {
            return original;
        }
        if (this.frmc$cachedNormalFace == null) {
            int computedNormal = ModelQuadUtil.calculateNormal((BakedQuadView) this);
            this.frmc$cachedNormalFace = ModelQuadUtil.findNormalFace(computedNormal);
        }
        return this.frmc$cachedNormalFace;
    }
}
