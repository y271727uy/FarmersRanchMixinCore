package com.y271727uy.FRMC.mixin.oculus.perf;

import com.google.common.collect.ImmutableList;
import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import net.irisshaders.iris.shaderpack.include.IncludeProcessor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collections;
import java.util.Map;

@Mixin(value = IncludeProcessor.class, remap = false)
public abstract class IncludeProcessorThreadSafeMixin {
    @Shadow
    @Final
    @Mutable
    private Map<AbsolutePackPath, ImmutableList<String>> cache;

    @Inject(method = "<init>", at = @At("TAIL"), require = 0)
    private void frmc$synchronizeIncludeCache(CallbackInfo ci) {
        this.cache = Collections.synchronizedMap(this.cache);
    }
}
