package com.y271727uy.FRMC.mixin.chloride.entityactivity;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.y271727uy.FRMC.integration.chloride.ChlorideVisibilityBridge;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Observes the final client render decision for the existing activity manager (每实体每帧调用，用原始 boolean 避免装箱). */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
    private boolean frmc$observeFinalDecision(boolean visible, Entity entity) {
        ChlorideVisibilityBridge.observe(entity, visible);
        return visible;
    }
}
