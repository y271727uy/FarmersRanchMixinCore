package com.y271727uy.FRMC.mixin.sophisticatedbackpacks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.RegistryObject;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackBlock;
import net.p3pp3rf1y.sophisticatedbackpacks.client.render.BackpackDynamicModel;
import net.p3pp3rf1y.sophisticatedbackpacks.client.render.ClientBackpackShapeProvider;
import net.p3pp3rf1y.sophisticatedbackpacks.init.ModBlocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * 资源重载时 {@code rebuildShapes} 在主线程上为 6 种背包的每个方块状态组合、旋转碰撞形状（约 0.6 秒）。
 * 形状由烘焙模型的 {@code getShape} 算出并存进模型自己的 ConcurrentHashMap，计算只用不可变的零件形状。
 * 这里在原方法前，先在主线程取模型（与原方法相同的调用），再并行调用同一个 {@code getShape} 把缓存填好；
 * 原方法随后照常执行、全部命中缓存，结果不变。预热出错则忽略，原方法自己会再算。
 * Checked against Sophisticated Backpacks 1.20.1-3.26.27.2293.
 */
@Mixin(value = ClientBackpackShapeProvider.class, remap = false)
public abstract class ClientBackpackShapeProviderMixin {
    @Inject(method = "rebuildShapes", at = @At("HEAD"))
    private void frmc$prewarmShapesInParallel(CallbackInfo ci) {
        try {
            BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
            if (dispatcher == null) {
                return;
            }
            List<Runnable> work = new ArrayList<>();
            for (RegistryObject<? extends Block> backpack : List.of(ModBlocks.BACKPACK, ModBlocks.COPPER_BACKPACK,
                    ModBlocks.IRON_BACKPACK, ModBlocks.GOLD_BACKPACK, ModBlocks.DIAMOND_BACKPACK, ModBlocks.NETHERITE_BACKPACK)) {
                for (BlockState state : backpack.get().getStateDefinition().getPossibleStates()) {
                    BakedModel model = dispatcher.getBlockModel(state);
                    if (model instanceof BackpackDynamicModel.BackpackBakedModel backpackModel) {
                        Direction facing = state.getValue(BackpackBlock.FACING);
                        boolean left = state.getValue(BackpackBlock.LEFT_TANK);
                        boolean right = state.getValue(BackpackBlock.RIGHT_TANK);
                        boolean battery = state.getValue(BackpackBlock.BATTERY);
                        boolean sleepingBag = state.getValue(BackpackBlock.SLEEPING_BAG);
                        work.add(() -> backpackModel.getShape(facing, left, right, battery, sleepingBag));
                    }
                }
            }
            work.parallelStream().forEach(task -> {
                try {
                    task.run();
                } catch (RuntimeException ignored) {
                    // 原方法会在主线程上重新计算并照原样报错
                }
            });
        } catch (NoSuchFieldError | NoSuchMethodError ignored) {
            // 旧版背包没有睡袋状态或五参数 getShape，交给原方法计算。
        } catch (RuntimeException ignored) {
            // 预热只是提速
        }
    }
}
