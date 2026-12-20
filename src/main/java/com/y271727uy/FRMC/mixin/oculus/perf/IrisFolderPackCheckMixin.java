package com.y271727uy.FRMC.mixin.oculus.perf;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import net.irisshaders.iris.Iris;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Files;
import java.nio.file.Path;

@Mixin(value = Iris.class, remap = false)
public abstract class IrisFolderPackCheckMixin {
    @Inject(
        method = "isValidShaderpack",
        at = @At(
            value = "INVOKE",
            target = "Ljava/nio/file/Files;walk(Ljava/nio/file/Path;[Ljava/nio/file/FileVisitOption;)Ljava/util/stream/Stream;",
            ordinal = 0
        ),
        cancellable = true,
        require = 0
    )
    private static void frmc$checkShadersDirDirectly(Path shaderpack, CallbackInfoReturnable<Boolean> cir) {
        if (EmbeddiumPortConfig.oculusShaderCacheAndUiFixes()) {
            cir.setReturnValue(Files.isDirectory(shaderpack.resolve("shaders")));
        }
    }
}
