package com.y271727uy.FRMC.mixin.oculus.perf;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.helpers.Tri;
import net.irisshaders.iris.pipeline.transform.Patch;
import net.irisshaders.iris.pipeline.transform.parameter.Parameters;
import net.irisshaders.iris.shaderpack.texture.TextureStage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Objects;

@Mixin(value = Parameters.class, remap = false)
public abstract class ParametersCacheKeyMixin {
    @Shadow
    @Final
    public Patch patch;

    @Shadow
    @Final
    private Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap;

    @Inject(method = "hashCode", at = @At("HEAD"), cancellable = true, require = 0)
    private void frmc$hashWithoutType(CallbackInfoReturnable<Integer> cir) {
        if (!EmbeddiumPortConfig.oculusShaderCacheAndUiFixes()) {
            return;
        }
        int result = 1;
        result = 31 * result + (this.patch == null ? 0 : this.patch.hashCode());
        result = 31 * result + (this.textureMap == null ? 0 : this.textureMap.hashCode());
        cir.setReturnValue(result);
    }

    @Inject(method = "equals", at = @At("HEAD"), cancellable = true, require = 0)
    private void frmc$equalsWithoutType(Object obj, CallbackInfoReturnable<Boolean> cir) {
        if (!EmbeddiumPortConfig.oculusShaderCacheAndUiFixes()) {
            return;
        }
        if ((Object) this == obj) {
            cir.setReturnValue(true);
            return;
        }
        if (obj == null || this.getClass() != obj.getClass()) {
            cir.setReturnValue(false);
            return;
        }
        Parameters other = (Parameters) obj;
        if (this.patch != other.patch) {
            cir.setReturnValue(false);
            return;
        }
        cir.setReturnValue(Objects.equals(this.textureMap, other.getTextureMap()));
    }
}
