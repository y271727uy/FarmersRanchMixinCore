package com.y271727uy.FRMC.mixin.touhoulittlemaid;

import com.github.tartaricacid.touhoulittlemaid.client.resource.GeckoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.file.AnimationFile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.y271727uy.FRMC.integration.touhoulittlemaid.AnimationParseCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.IOException;
import java.io.InputStream;

@Mixin(value = GeckoModelLoader.class, remap = false)
public abstract class GeckoModelLoaderMixin {
    // TLM 将源动画复制到每个模型独立的目标表，和默认动画的合并、条件注册仍由它逐个执行。
    @WrapOperation(method = "mergeAnimationFile(Ljava/io/InputStream;Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/file/AnimationFile;)V",
            at = @At(value = "INVOKE", target = "Lcom/github/tartaricacid/touhoulittlemaid/client/resource/GeckoModelLoader;getAnimationFile(Ljava/io/InputStream;)Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/file/AnimationFile;"),
            require = 0)
    private static AnimationFile frmc$reuseSource(InputStream input, Operation<AnimationFile> original) throws IOException {
        return AnimationParseCache.MAID.parse(input, stream -> original.call(stream));
    }
}
