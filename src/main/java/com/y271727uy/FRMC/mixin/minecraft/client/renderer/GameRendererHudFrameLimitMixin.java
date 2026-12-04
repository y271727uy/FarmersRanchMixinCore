package com.y271727uy.FRMC.mixin.minecraft.client.renderer;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.y271727uy.FRMC.capability.hud.HudFrameLimiter;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** HUD 限帧：包住 GameRenderer 里对 {@code Gui.render} 的调用；限帧关闭时原样调用。 */
@Mixin(GameRenderer.class)
public abstract class GameRendererHudFrameLimitMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;F)V"))
    private void frmc$limitHudFrames(Gui gui, GuiGraphics guiGraphics, float partialTick, Operation<Void> original) {
        HudFrameLimiter.render(guiGraphics, partialTick, () -> original.call(gui, guiGraphics, partialTick));
    }
}
