package com.y271727uy.FRMC.mixin.stellarview;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.y271727uy.FRMC.integration.stellarview.SkyObjectBatcher;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.povstalec.stellarview.client.render.space_objects.TexturedObjectRenderer;
import net.povstalec.stellarview.common.util.Color;
import net.povstalec.stellarview.common.util.SphericalCoords;
import net.povstalec.stellarview.common.util.UV;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 所有贴图天体（行星、卫星、恒星、星云、引力透镜）的每一层都经过这个静态方法；能合批的就放进 {@link SkyObjectBatcher}。 */
@Mixin(value = TexturedObjectRenderer.class, remap = false)
public abstract class TexturedObjectRendererBatchMixin {
    @Inject(method = "renderOnSphere", at = @At("HEAD"), cancellable = true, require = 1)
    private static void frmc$batch(Color.FloatRGBA rgba, Color.FloatRGBA secondaryRGBA, ResourceLocation texture,
                                   UV.Quad uv, ClientLevel level, Camera camera, BufferBuilder bufferbuilder,
                                   Matrix4f lastMatrix, SphericalCoords sphericalCoords, long ticks, double distance,
                                   float partialTicks, float brightness, float size, float rotation,
                                   boolean shouldBlend, CallbackInfo ci) {
        if (SkyObjectBatcher.tryEnqueue(rgba, secondaryRGBA, texture, uv, lastMatrix, sphericalCoords, ticks,
                brightness, size, rotation, shouldBlend)) {
            ci.cancel();
        }
    }
}
