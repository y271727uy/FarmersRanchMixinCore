package com.y271727uy.FRMC.mixin.chloride.yaxisfreeze;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.y271727uy.FRMC.integration.chloride.ChlorideVisibilityBridge;
import me.srrapero720.chloride.impl.EntityCulling;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Hooks Chloride's own entity-distance decision, including its configured Y range (原始 boolean，不装箱). */
@Mixin(value = EntityCulling.class, remap = false)
public abstract class EntityCullingMixin {
    @ModifyReturnValue(method = "isEntityInRange(Lnet/minecraft/world/entity/Entity;DDDII)Z", at = @At("RETURN"))
    private static boolean frmc$observeYAxisDecision(boolean inRange, Entity entity) {
        ChlorideVisibilityBridge.observeYAxis(entity, inRange);
        return inRange;
    }
}
