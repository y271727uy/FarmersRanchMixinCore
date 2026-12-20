package com.y271727uy.FRMC.mixin.oculus.flywheel.iris;

import com.google.common.collect.ImmutableList;
import com.y271727uy.FRMC.integration.oculus.flywheel.IrisFlwCompat;
import net.irisshaders.iris.shaderpack.include.ShaderPackSourceNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(value = ShaderPackSourceNames.class, remap = false)
public abstract class ShaderPackSourceNamesMixin {
    @Invoker("addStarts")
    private static void frmc$callAddStarts(ImmutableList.Builder<String> potentialFileNames, String baseName) {
        throw new AssertionError();
    }

    @Inject(
        method = "findPotentialStarts",
        at = @At(
            value = "INVOKE",
            target = "Lcom/google/common/collect/ImmutableList$Builder;build()Lcom/google/common/collect/ImmutableList;"
        ),
        locals = LocalCapture.CAPTURE_FAILEXCEPTION
    )
    private static void frmc$addFlywheelStarts(
        CallbackInfoReturnable<ImmutableList<String>> cir,
        ImmutableList.Builder<String> builder
    ) {
        if (!IrisFlwCompat.isEnabled()) {
            return;
        }
        frmc$callAddStarts(builder, "gbuffers_flw");
        frmc$callAddStarts(builder, "shadow_flw");
    }
}
