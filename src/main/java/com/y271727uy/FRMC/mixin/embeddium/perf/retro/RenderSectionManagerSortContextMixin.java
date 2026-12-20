package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.y271727uy.FRMC.integration.embeddium.perf.IrisShadowStateBridge;
import com.y271727uy.FRMC.integration.embeddium.perf.SortCameraContext;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
import me.jellysquid.mods.sodium.client.render.viewport.Viewport;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderSectionManager.class, priority = 1100, remap = false)
public abstract class RenderSectionManagerSortContextMixin {
    @Inject(
        method = "createTerrainRenderList(Lnet/minecraft/client/Camera;Lme/jellysquid/mods/sodium/client/render/viewport/Viewport;IZ)V",
        at = @At("HEAD"),
        require = 0
    )
    private void frmc$pushSortCamera(Camera camera, Viewport viewport, int frame, boolean spectator, CallbackInfo ci) {
        if (IrisShadowStateBridge.isShadowPassActive()) {
            return;
        }
        SortCameraContext.pushCamera(camera);
    }

    @Inject(
        method = "createTerrainRenderList(Lnet/minecraft/client/Camera;Lme/jellysquid/mods/sodium/client/render/viewport/Viewport;IZ)V",
        at = @At("RETURN"),
        require = 0
    )
    private void frmc$popSortCamera(Camera camera, Viewport viewport, int frame, boolean spectator, CallbackInfo ci) {
        if (IrisShadowStateBridge.isShadowPassActive()) {
            return;
        }
        SortCameraContext.popCamera();
    }
}
