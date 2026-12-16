package com.y271727uy.FRMC.mixin.untamed_wilds;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.y271727uy.FRMC.integration.untamed_wilds.SpeciesDataAccess;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import untamedwilds.entity.ComplexMob;
import untamedwilds.util.EntityDataHolder;

@Pseudo
@Mixin(value = ComplexMob.class, remap = false)
public abstract class ComplexMobDataMixin {
    @WrapMethod(method = "getEntityData(Lnet/minecraft/world/entity/EntityType;)Luntamedwilds/util/EntityDataHolder;", require = 1)
    private static EntityDataHolder frmc$lookupSpecies(EntityType<?> type, Operation<EntityDataHolder> original) {
        return SpeciesDataAccess.lookup(() -> original.call(type));
    }
}
