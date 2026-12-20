package com.y271727uy.FRMC.mixin.oculus.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.regex.Pattern;

@Mixin(value = TransformPatcher.class, remap = false)
public abstract class TransformPatcherPerfMixin {
    @WrapOperation(
        method = "<clinit>",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/regex/Pattern;compile(Ljava/lang/String;I)Ljava/util/regex/Pattern;"
        ),
        require = 0
    )
    private static Pattern frmc$avoidVersionRegexBacktracking(String regex, int flags, Operation<Pattern> original) {
        if (EmbeddiumPortConfig.oculusShaderCacheAndUiFixes() && "^.*#version\\s+(\\d+)".equals(regex)) {
            return original.call("#version\\s+(\\d+)", flags);
        }
        return original.call(regex, flags);
    }
}
