package com.y271727uy.FRMC.mixin.untamed_wilds.util;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.y271727uy.FRMC.integration.untamed_wilds.SpeciesDataAccess;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import untamedwilds.entity.ComplexMob;
import untamedwilds.util.EntityDataHolder;

@Pseudo
@Mixin(targets = "untamedwilds.util.EntityDataListenerEvent", remap = false)
public abstract class EntityDataListenerEventMixin {
    @WrapMethod(method = "registerEntityData", require = 1)
    private static EntityDataHolder frmc$registerSpecies(EntityType<?> type, Operation<EntityDataHolder> original) {
        return SpeciesDataAccess.register(ComplexMob.ENTITY_DATA_HASH, ComplexMob.CLIENT_DATA_HASH, type,
                () -> original.call(type));
    }
}
