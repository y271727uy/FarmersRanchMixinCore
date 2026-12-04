package com.y271727uy.FRMC.mixin.stellarview;

import com.y271727uy.FRMC.integration.stellarview.SkyDiagnostics;
import net.povstalec.stellarview.client.render.shader.CelestialShaderInstance;
import net.povstalec.stellarview.client.util.CelestialInstancedBuffer;
import net.povstalec.stellarview.common.util.SpaceCoords;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 天空诊断：统计星星/尘埃的实例化绘制次数和实例数（只在 sky_diagnostics 开启时生效）。 */
@Mixin(value = CelestialInstancedBuffer.class, remap = false)
public abstract class CelestialInstancedBufferDiagnosticsMixin {
    @Inject(method = "drawWithShader", at = @At("HEAD"), require = 0)
    private void frmc$countInstances(Matrix4f pose, Matrix4f projection, SpaceCoords difference,
                                     CelestialShaderInstance shader, int instances, CallbackInfo ci) {
        SkyDiagnostics.instancedDraw(instances);
    }
}
