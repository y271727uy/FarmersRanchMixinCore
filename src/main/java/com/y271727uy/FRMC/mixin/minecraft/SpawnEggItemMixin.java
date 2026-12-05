package com.y271727uy.FRMC.mixin.minecraft;

import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 有些模组的刷怪蛋给父类传 null、靠 Supplier 延迟取实体类型；进世界注册表同步的瞬间 Supplier 可能返回 null，
 * 此时原版 requiredFeatures() 直接对 null 取特性集合而崩溃（重建创造模式物品栏时会调用）。
 * 实体类型为空时按"不要求任何特性"处理，与普通物品一致；每个物品只记一次日志。
 */
@Mixin(SpawnEggItem.class)
public abstract class SpawnEggItemMixin {
    @Unique
    private static final Logger frmc$LOGGER = LogUtils.getLogger();
    @Unique
    private boolean frmc$warnedNullType;

    @Shadow(remap = false)
    protected abstract EntityType<?> getDefaultType();

    @Inject(method = "requiredFeatures", at = @At("HEAD"), cancellable = true)
    private void frmc$nullTypeFeatures(CallbackInfoReturnable<FeatureFlagSet> cir) {
        if (getDefaultType() == null) {
            if (!frmc$warnedNullType) {
                frmc$warnedNullType = true;
                frmc$LOGGER.warn("Spawn egg {} has no entity type yet; treating it as requiring no features",
                        ForgeRegistries.ITEMS.getKey((SpawnEggItem) (Object) this));
            }
            cir.setReturnValue(FeatureFlagSet.of());
        }
    }
}
