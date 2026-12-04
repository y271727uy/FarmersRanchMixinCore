package com.y271727uy.FRMC.mixin.stellarview;

import com.y271727uy.FRMC.integration.stellarview.SkyDiagnostics;
import com.y271727uy.FRMC.integration.stellarview.StarCulling;
import com.y271727uy.FRMC.integration.stellarview.StarCullingHolder;
import net.povstalec.stellarview.client.render.SpaceRenderer;
import net.povstalec.stellarview.client.render.shader.CelestialShaderInstance;
import net.povstalec.stellarview.client.util.CelestialInstancedBuffer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 星星视锥剔除：上传星星实例时按方向重排并建分块表；绘制时只提交视野内的分块。
 * 尘埃云等其他实例缓冲不受影响（没有分块表就原样绘制）。
 */
@Mixin(value = CelestialInstancedBuffer.class, remap = false)
public abstract class CelestialInstancedBufferStarCullingMixin implements StarCullingHolder {
    @Unique
    private StarCulling.Table frmc$starCulling;
    @Unique
    private static Matrix4f frmc$modelView;
    @Unique
    private static Matrix4f frmc$projection;
    @Unique
    private static Vector3f frmc$relativeLy;
    @Unique
    private static Vector3f frmc$relativeKm;

    @Shadow
    public abstract void draw(int instances);

    @Override
    public StarCulling.Table frmc$getStarCulling() {
        return frmc$starCulling;
    }

    @Override
    public void frmc$setStarCulling(StarCulling.Table table) {
        frmc$starCulling = table;
    }

    @Inject(method = "upload", at = @At("HEAD"), require = 0)
    private void frmc$prepareStarCulling(float[] instances, boolean hasTexture, CallbackInfo ci) {
        frmc$starCulling = StarCulling.prepareUpload(instances);
    }

    @Inject(method = "_drawWithShader", at = @At("HEAD"), require = 0)
    private void frmc$captureDrawState(Matrix4f modelView, Matrix4f projection, Vector3f relativeLy, Vector3f relativeKm,
                                       CelestialShaderInstance shader, int instances, CallbackInfo ci) {
        frmc$modelView = modelView;
        frmc$projection = projection;
        frmc$relativeLy = relativeLy;
        frmc$relativeKm = relativeKm;
    }

    @Redirect(method = "_drawWithShader", at = @At(value = "INVOKE",
            target = "Lnet/povstalec/stellarview/client/util/CelestialInstancedBuffer;draw(I)V"), require = 0)
    private void frmc$drawVisibleStars(CelestialInstancedBuffer self, int instances) {
        StarCulling.Table table = frmc$starCulling;
        int drawn = table == null ? -1 : StarCulling.draw(table, frmc$modelView, frmc$projection, frmc$relativeLy,
                frmc$relativeKm, SpaceRenderer.lensingIntensity, instances);
        if (drawn < 0) {
            this.draw(instances);
            drawn = instances;
        }
        SkyDiagnostics.drawnInstances(drawn);
    }
}
