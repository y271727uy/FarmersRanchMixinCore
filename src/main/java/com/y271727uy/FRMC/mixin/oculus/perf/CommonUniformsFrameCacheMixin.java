package com.y271727uy.FRMC.mixin.oculus.perf;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.y271727uy.FRMC.integration.oculus.perf.OculusFrameContextCache;
import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.uniforms.CommonUniforms;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CommonUniforms.class, remap = false)
public abstract class CommonUniformsFrameCacheMixin {
    @Inject(method = "getRainStrength", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$cacheRainStrength(CallbackInfoReturnable<Float> cir) {
        if (EmbeddiumPortConfig.oculusFrameUniformCache()) {
            cir.setReturnValue(OculusFrameContextCache.rainStrength());
        }
    }

    @Inject(method = "getEyeBrightness", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$cacheEyeBrightness(CallbackInfoReturnable<Vector2i> cir) {
        if (EmbeddiumPortConfig.oculusFrameUniformCache()) {
            cir.setReturnValue(OculusFrameContextCache.eyeBrightness());
        }
    }

    @Inject(method = "getNightVision", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$cacheNightVision(CallbackInfoReturnable<Float> cir) {
        if (EmbeddiumPortConfig.oculusFrameUniformCache()) {
            cir.setReturnValue(OculusFrameContextCache.nightVision());
        }
    }

    @Inject(method = "isEyeInWater", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$cacheEyeInWater(CallbackInfoReturnable<Integer> cir) {
        if (EmbeddiumPortConfig.oculusFrameUniformCache()) {
            cir.setReturnValue(OculusFrameContextCache.eyeInWater());
        }
    }

    @Inject(method = "isOnGround", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$cacheOnGround(CallbackInfoReturnable<Boolean> cir) {
        if (EmbeddiumPortConfig.oculusFrameUniformCache()) {
            cir.setReturnValue(OculusFrameContextCache.onGround());
        }
    }

    @Inject(method = "isHurt", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$cacheHurt(CallbackInfoReturnable<Boolean> cir) {
        if (EmbeddiumPortConfig.oculusFrameUniformCache()) {
            cir.setReturnValue(OculusFrameContextCache.hurt());
        }
    }

    @Inject(method = "isInvisible", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$cacheInvisible(CallbackInfoReturnable<Boolean> cir) {
        if (EmbeddiumPortConfig.oculusFrameUniformCache()) {
            cir.setReturnValue(OculusFrameContextCache.invisible());
        }
    }

    @Inject(method = "isBurning", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$cacheBurning(CallbackInfoReturnable<Boolean> cir) {
        if (EmbeddiumPortConfig.oculusFrameUniformCache()) {
            cir.setReturnValue(OculusFrameContextCache.burning());
        }
    }

    @Inject(method = "isSneaking", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$cacheSneaking(CallbackInfoReturnable<Boolean> cir) {
        if (EmbeddiumPortConfig.oculusFrameUniformCache()) {
            cir.setReturnValue(OculusFrameContextCache.sneaking());
        }
    }

    @Inject(method = "isSprinting", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$cacheSprinting(CallbackInfoReturnable<Boolean> cir) {
        if (EmbeddiumPortConfig.oculusFrameUniformCache()) {
            cir.setReturnValue(OculusFrameContextCache.sprinting());
        }
    }

    @ModifyVariable(method = "generalCommonUniforms", at = @At("HEAD"), argsOnly = true, require = 0)
    private static UniformHolder frmc$wrapGeneralUniformHolder(UniformHolder holder) {
        return OculusFrameContextCache.wrapGeneralUniformHolder(holder);
    }
}
