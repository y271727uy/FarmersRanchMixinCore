package com.y271727uy.FRMC.mixin.stellarview;

import com.y271727uy.FRMC.integration.oculus.OculusIntegration;
import com.y271727uy.FRMC.mixin.minecraft.client.renderer.ShaderInstanceSamplerNamesAccessor;
import net.povstalec.stellarview.client.render.shader.CelestialShaderInstance;
import net.povstalec.stellarview.client.util.CelestialInstancedBuffer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code CelestialInstancedBuffer._drawWithShader} 每次绘制都循环 12 次 {@code setSampler("Sampler" + i, ...)}：拼 12 个字符串、
 * 写 12 次哈希表，每帧 35–46 次绘制。{@code ShaderInstance.apply} 只会绑定着色器真正声明的采样器，其余写入没有作用，
 * 所以把循环次数改成该着色器用到的最大 SamplerN 编号 + 1（星星着色器为 0，带贴图的为 1）。
 * 拿不到采样器名、或光影包开着时保持原来的 12。
 */
@Mixin(value = CelestialInstancedBuffer.class, remap = false)
public abstract class CelestialInstancedBufferSamplerMixin {
    @Unique
    private static final Map<CelestialShaderInstance, Integer> FRMC$SAMPLER_COUNTS = new IdentityHashMap<>();
    @Unique
    private static int frmc$samplerCount = 12;

    @Inject(method = "_drawWithShader", at = @At("HEAD"), require = 0)
    private void frmc$lookUpSamplerCount(Matrix4f modelView, Matrix4f projection, Vector3f relativeLy, Vector3f relativeKm,
                                         CelestialShaderInstance shader, int instances, CallbackInfo ci) {
        frmc$samplerCount = shader == null || OculusIntegration.isShaderPackInUse()
                ? 12 : FRMC$SAMPLER_COUNTS.computeIfAbsent(shader, CelestialInstancedBufferSamplerMixin::frmc$countSamplers);
    }

    @ModifyConstant(method = "_drawWithShader", constant = @Constant(intValue = 12), require = 0)
    private int frmc$limitSamplerLoop(int original) {
        return Math.min(original, frmc$samplerCount);
    }

    @Unique
    private static int frmc$countSamplers(CelestialShaderInstance shader) {
        List<String> names;
        try {
            names = ((ShaderInstanceSamplerNamesAccessor) shader).frmc$getSamplerNames();
        } catch (RuntimeException e) {
            return 12;
        }
        if (names == null) {
            return 12;
        }
        int count = 0;
        for (String name : names) {
            if (!name.startsWith("Sampler")) {
                // 非常规名字：Stellar View 的循环不会设置它，也就不影响；但为稳妥起见保持原样。
                return 12;
            }
            try {
                int index = Integer.parseInt(name.substring("Sampler".length()));
                if (index < 0 || index >= 12) {
                    return 12;
                }
                count = Math.max(count, index + 1);
            } catch (NumberFormatException e) {
                return 12;
            }
        }
        return count;
    }
}
