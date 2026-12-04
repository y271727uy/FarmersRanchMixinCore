package com.y271727uy.FRMC.mixin.stellarview;

import com.y271727uy.FRMC.integration.stellarview.StarCulling;
import net.povstalec.stellarview.common.util.SpaceCoords;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 标出"正在上传/绘制星星缓冲"的范围，并记下观察点（换算方式与 {@code CelestialInstancedBuffer.drawWithShader} 相同）。 */
@Mixin(targets = "net.povstalec.stellarview.client.util.StarData$LOD", remap = false)
public abstract class StarDataLodStarCullingMixin {
    @Inject(method = "renderInstancedStarBuffer", at = @At("HEAD"), require = 0)
    private void frmc$enterStarLod(Matrix4f pose, Matrix4f projection, SpaceCoords difference, boolean hasTexture,
                                   CallbackInfo ci) {
        StarCulling.enterStarLod((float) difference.x().ly(), (float) difference.y().ly(), (float) difference.z().ly(),
                (float) difference.z().km());
    }

    @Inject(method = "renderInstancedStarBuffer", at = @At("RETURN"), require = 0)
    private void frmc$exitStarLod(Matrix4f pose, Matrix4f projection, SpaceCoords difference, boolean hasTexture,
                                  CallbackInfo ci) {
        StarCulling.exitStarLod();
    }
}
