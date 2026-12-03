package com.y271727uy.FRMC.mixin.minecraft.block;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.y271727uy.FRMC.integration.minecraft.FarmlandWaterCache;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FarmBlock.class)
public abstract class FarmlandWaterSearchMixin {
    @Inject(method = "isNearWater", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$tryKnownWater(LevelReader level, BlockPos soilPos, CallbackInfoReturnable<Boolean> cir) {
        Long2LongOpenHashMap sources = frmc$waterSources(level, soilPos, false);
        if (sources == null) {
            return;
        }

        long soilKey = soilPos.asLong();
        long waterKey = sources.get(soilKey);
        if (waterKey == sources.defaultReturnValue()) {
            return;
        }

        BlockPos waterPos = BlockPos.of(waterKey);
        BlockState soil = level.getBlockState(soilPos);
        if (soil.is(Blocks.FARMLAND) && level.hasChunkAt(waterPos)) {
            FluidState fluid = level.getFluidState(waterPos);
            if (frmc$isVanillaWater(fluid) && soil.canBeHydrated(level, soilPos, fluid, waterPos)) {
                cir.setReturnValue(true);
                return;
            }
        }
        sources.remove(soilKey);
    }

    @WrapOperation(method = "isNearWater", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/state/BlockState;canBeHydrated(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;)Z",
        remap = false))
    private static boolean frmc$rememberFoundWater(BlockState soil, BlockGetter level, BlockPos soilPos,
            FluidState fluid, BlockPos waterPos, Operation<Boolean> original) {
        boolean hydrated = original.call(soil, level, soilPos, fluid, waterPos);
        if (hydrated && soil.is(Blocks.FARMLAND) && frmc$isVanillaWater(fluid) && level instanceof LevelReader reader) {
            Long2LongOpenHashMap sources = frmc$waterSources(reader, soilPos, true);
            if (sources != null) {
                sources.put(soilPos.asLong(), waterPos.asLong());
            }
        }
        return hydrated;
    }

    @Unique
    private static Long2LongOpenHashMap frmc$waterSources(LevelReader level, BlockPos soilPos, boolean create) {
        if (level instanceof ServerLevel server && server.getServer().isSameThread()
                && server.getChunkSource().getChunkNow(soilPos.getX() >> 4, soilPos.getZ() >> 4) instanceof FarmlandWaterCache cache) {
            return cache.frmc$farmlandWaterSources(create);
        }
        return null;
    }

    @Unique
    private static boolean frmc$isVanillaWater(FluidState fluid) {
        return fluid.is(Fluids.WATER) || fluid.is(Fluids.FLOWING_WATER);
    }
}
