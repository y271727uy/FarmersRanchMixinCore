package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.FluidRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = FluidRenderer.class, remap = false)
public abstract class FluidRendererWaterloggedMixin {
    @Shadow
    @Final
    private BlockPos.MutableBlockPos scratchPos;

    @WrapMethod(
        method = "isFluidOccluded(Lnet/minecraft/world/level/BlockAndTintGetter;IIILnet/minecraft/core/Direction;Lnet/minecraft/world/level/material/Fluid;)Z",
        require = 0
    )
    private boolean frmc$fixWaterloggedOcclusion(
        BlockAndTintGetter world,
        int x,
        int y,
        int z,
        Direction dir,
        Fluid fluid,
        Operation<Boolean> original
    ) {
        if (!EmbeddiumPortConfig.waterloggedFluidCullFix()) {
            return original.call(world, x, y, z, dir, fluid);
        }
        if (world.getFluidState(this.scratchPos.set(
            x + dir.getStepX(),
            y + dir.getStepY(),
            z + dir.getStepZ()
        )).getType().isSame(fluid)) {
            return true;
        }

        BlockPos pos = this.scratchPos.set(x, y, z);
        BlockState state = world.getBlockState(pos);
        if (!state.canOcclude()) {
            return false;
        }
        VoxelShape shape = state.getOcclusionShape(world, pos);
        if (shape == Shapes.empty()) {
            return false;
        }
        if (shape == Shapes.block()) {
            return true;
        }
        return Shapes.blockOccudes(Shapes.block(), shape, dir.getOpposite());
    }
}
