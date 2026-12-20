package com.y271727uy.FRMC.mixin.oculus.flywheel.iris;

import com.y271727uy.FRMC.integration.oculus.flywheel.accessors.ProgramDirectivesAccessor;
import java.util.Optional;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.shaderpack.properties.ProgramDirectives;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ProgramDirectives.class, remap = false)
public class ProgramDirectivesMixin implements ProgramDirectivesAccessor {
    @Unique
    private AlphaTest frmc$flwAlphaTestOverride;

    @Override
    public void frmc$setFlwAlphaTestOverride(AlphaTest alphaTest) {
        this.frmc$flwAlphaTestOverride = alphaTest;
    }

    @Inject(method = "getAlphaTestOverride", at = @At("HEAD"), cancellable = true)
    private void frmc$injectAlphaTestOverride(CallbackInfoReturnable<Optional<AlphaTest>> cir) {
        if (this.frmc$flwAlphaTestOverride != null) {
            cir.setReturnValue(Optional.of(this.frmc$flwAlphaTestOverride));
        }
    }
}
