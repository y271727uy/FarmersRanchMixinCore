package com.y271727uy.FRMC.mixin.guideme;

import com.y271727uy.FRMC.integration.guideme.scene.SceneLevelLayers;
import guideme.scene.level.GuidebookLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.WritableLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

import java.util.function.Supplier;

/**
 * 分层查看：只显示某一层时，其他层的方块对 GuideME 的渲染、点选与面剔除都表现为空气。
 * 只作用于指南场景的虚拟世界，真实世界的 Level 不受影响；场景边界取自 filledBlocks，不变。
 */
@Pseudo
@Mixin(GuidebookLevel.class)
public abstract class GuidebookLevelMixin extends Level implements SceneLevelLayers {
    @Unique
    private int frmc$visibleLayer = SceneLevelLayers.ALL;

    protected GuidebookLevelMixin(WritableLevelData levelData, ResourceKey<Level> dimension, RegistryAccess registryAccess,
                                  Holder<DimensionType> dimensionType, Supplier<ProfilerFiller> profiler,
                                  boolean isClientSide, boolean isDebug, long biomeZoomSeed, int maxChainedNeighborUpdates) {
        super(levelData, dimension, registryAccess, dimensionType, profiler, isClientSide, isDebug, biomeZoomSeed,
                maxChainedNeighborUpdates);
    }

    @Override
    public int frmc$getVisibleLayer() {
        return frmc$visibleLayer;
    }

    @Override
    public void frmc$setVisibleLayer(int y) {
        frmc$visibleLayer = y;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        if (frmc$visibleLayer != SceneLevelLayers.ALL && pos.getY() != frmc$visibleLayer) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        if (frmc$visibleLayer != SceneLevelLayers.ALL && pos.getY() != frmc$visibleLayer) {
            return Fluids.EMPTY.defaultFluidState();
        }
        return super.getFluidState(pos);
    }
}
