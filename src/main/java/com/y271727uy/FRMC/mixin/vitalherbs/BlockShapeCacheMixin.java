package com.y271727uy.FRMC.mixin.vitalherbs;

import net.mcreator.vitalherbs.block.HerbBathBlock;
import net.mcreator.vitalherbs.block.OilExtractorBlock;
import net.mcreator.vitalherbs.block.PedestalBlock;
import net.mcreator.vitalherbs.block.TeapotBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vital Herbs 6.1.1 这四个 MCreator 方块的 {@code getShape} 每次调用都按 FACING 现场
 * {@code Shapes.or(box(...), 十几个 box)}，经 stream 合并；实体碰撞（{@code getCollisionShape}）和准星/射线
 * （{@code ClipContext}）每帧大量调用它，spark 里四个合计约占渲染线程 5.6%，服务端碰撞同样会走到。
 *
 * <p>字节码确认这四个 {@code getShape} 只读 {@code state}，不读 level、pos、context，所以按 BlockState 缓存
 * 返回值，结果与原实现完全相同。VoxelShape 不可变，跨线程共享安全。每个目标类各自拥有一份缓存。
 *
 * <p>方法名同时写 mojmap 名和 SRG 名（开发环境 / 生产环境），{@code require = 0}：Vital Herbs 改了实现时只是不生效。
 */
@Mixin(value = {OilExtractorBlock.class, PedestalBlock.class, TeapotBlock.class, HerbBathBlock.class}, remap = false)
public abstract class BlockShapeCacheMixin {
    @Unique
    private static final Map<BlockState, VoxelShape> frmc$SHAPES = new ConcurrentHashMap<>();

    @Inject(
        method = {
            "getShape(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            "m_5940_(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
        },
        at = @At("HEAD"), cancellable = true, require = 0
    )
    private void frmc$cachedShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
                                  CallbackInfoReturnable<VoxelShape> cir) {
        VoxelShape cached = frmc$SHAPES.get(state);
        if (cached != null) {
            cir.setReturnValue(cached);
        }
    }

    @Inject(
        method = {
            "getShape(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            "m_5940_(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
        },
        at = @At("RETURN"), require = 0
    )
    private void frmc$storeShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
                                 CallbackInfoReturnable<VoxelShape> cir) {
        VoxelShape shape = cir.getReturnValue();
        if (shape != null) {
            frmc$SHAPES.putIfAbsent(state, shape);
        }
    }
}
