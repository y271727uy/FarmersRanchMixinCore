package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import me.jellysquid.mods.sodium.client.render.texture.SpriteUtil;
import net.minecraft.client.renderer.SpriteCoordinateExpander;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpriteCoordinateExpander.class)
public abstract class SpriteCoordinateExpanderMixin {
    @Inject(
        method = "<init>(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V",
        at = @At("RETURN"),
        require = 0
    )
    private void frmc$markWrappedSpriteActive(VertexConsumer delegate, TextureAtlasSprite sprite, CallbackInfo ci) {
        if (EmbeddiumPortConfig.glSyncAndMemorySafetyFixes()) {
            SpriteUtil.markSpriteActive(sprite);
        }
    }
}
