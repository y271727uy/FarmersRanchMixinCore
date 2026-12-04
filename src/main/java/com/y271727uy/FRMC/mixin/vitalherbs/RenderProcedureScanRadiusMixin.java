package com.y271727uy.FRMC.mixin.vitalherbs;

import com.y271727uy.FRMC.integration.vitalherbs.VitalHerbsRenderConfig;
import net.mcreator.vitalherbs.procedures.HerbBathRenderProcedure;
import net.mcreator.vitalherbs.procedures.IncenserenderProcedure;
import net.mcreator.vitalherbs.procedures.OilExtractorRenderProcedure;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Vital Herbs 6.1.1 的三个 MCreator 渲染过程每帧都从 {@code Options.getEffectiveRenderDistance()} 取半径 r，
 * 遍历玩家周围 (2r+1)² 个区块里的全部方块实体，找自己的方块再画物品和文字；三个过程各扫一遍。
 * 这里只把这一次取值换成 {@link VitalHerbsRenderConfig#scanRadius}（默认最多 4 个区块），其余逻辑不动。
 *
 * <p>{@code require = 0}：Vital Herbs 换了写法时只是不生效，不会让游戏启动失败。
 */
@Mixin(value = {OilExtractorRenderProcedure.class, HerbBathRenderProcedure.class, IncenserenderProcedure.class},
        remap = false)
public abstract class RenderProcedureScanRadiusMixin {
    @Redirect(
        method = {
            // 榨油机、香炉
            "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;)V",
            // 药浴：多了 x/y/z 三个参数
            "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDD)V"
        },
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getEffectiveRenderDistance()I", remap = true),
        require = 0
    )
    private static int frmc$capScanRadius(Options options) {
        return VitalHerbsRenderConfig.scanRadius(options.getEffectiveRenderDistance());
    }
}
