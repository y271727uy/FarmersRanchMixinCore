package com.y271727uy.FRMC.mixin.oculus.perf;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import net.irisshaders.iris.helpers.Tri;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Objects;

@Mixin(value = Tri.class, remap = false)
public abstract class TriEqualsPerfMixin<X, Y, Z> {
    @Shadow
    @Final
    private X first;

    @Shadow
    @Final
    private Y second;

    @Shadow
    @Final
    private Z third;

    @Inject(method = "equals", at = @At("HEAD"), cancellable = true, require = 0)
    private void frmc$valueEquals(Object obj, CallbackInfoReturnable<Boolean> cir) {
        if (!EmbeddiumPortConfig.oculusShaderCacheAndUiFixes()) {
            return;
        }
        if ((Object) this == obj) {
            cir.setReturnValue(true);
            return;
        }
        if (!(obj instanceof Tri<?, ?, ?> other)) {
            cir.setReturnValue(false);
            return;
        }
        cir.setReturnValue(
            Objects.equals(this.first, other.first())
                && Objects.equals(this.second, other.second())
                && Objects.equals(this.third, other.third())
        );
    }
}
