package com.y271727uy.FRMC.mixin.sereneseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sereneseasons.api.season.Season;
import sereneseasons.api.season.SeasonHelper;
import sereneseasons.init.ModTags;

import java.util.Set;

/**
 * Serene Seasons 的热带分支只认 summer_crops：登记了季节却不含夏季的作物在热带全年不长。
 * 这里只做“加法”：原版判定不可生长、且位于热带群系时，按热带旱/雨季补判一次。
 * <p>
 * Serene Seasons 的热带日历：雨季 = 初冬..晚春，旱季 = 初夏..晚秋。
 * 旱季放行秋季作物（夏季作物原版已放行），雨季放行春季或冬季作物；单个季节即可，不要求组合。
 * 原版返回 true 的情况一律不碰；非热带群系、不育群系保持原判。
 */
@Pseudo
@Mixin(targets = "sereneseasons.init.ModFertility", remap = false)
public abstract class ModFertilityTropicalMixin {
    @Shadow(remap = false)
    private static Set<String> springPlants;
    @Shadow(remap = false)
    private static Set<String> autumnPlants;
    @Shadow(remap = false)
    private static Set<String> winterPlants;

    @Inject(
        method = "isCropFertile(Ljava/lang/String;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z",
        at = @At("RETURN"),
        cancellable = true,
        remap = false,
        require = 0
    )
    private static void frmc$allowTropicalSeasonCrops(String cropName, Level level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            return;
        }

        Holder<Biome> biome = level.getBiome(pos);
        if (!biome.is(ModTags.Biomes.TROPICAL_BIOMES) || biome.is(ModTags.Biomes.INFERTILE_BIOMES)) {
            return;
        }

        Season.TropicalSeason tropicalSeason = SeasonHelper.getSeasonState(level).getTropicalSeason();
        boolean allowed = switch (tropicalSeason) {
            case EARLY_DRY, MID_DRY, LATE_DRY -> frmc$contains(autumnPlants, cropName);
            case EARLY_WET, MID_WET, LATE_WET -> frmc$contains(springPlants, cropName) || frmc$contains(winterPlants, cropName);
        };
        if (allowed) {
            cir.setReturnValue(true);
        }
    }

    private static boolean frmc$contains(Set<String> plants, String cropName) {
        return plants != null && plants.contains(cropName);
    }
}
