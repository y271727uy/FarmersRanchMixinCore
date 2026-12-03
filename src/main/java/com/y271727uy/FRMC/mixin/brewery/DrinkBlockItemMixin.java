package com.y271727uy.FRMC.mixin.brewery;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import net.satisfy.brewery.core.item.DrinkBlockItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DrinkBlockItem.class, remap = false)
public abstract class DrinkBlockItemMixin {
    @Unique
    private static final ResourceLocation FRMC_TANKARD = new ResourceLocation("brewinandchewin", "tankard");

    @ModifyExpressionValue(method = {"finishUsingItem", "m_5922_"}, at = @At(value = "NEW",
        target = "(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private ItemStack frmc$returnTankardAfterDrinking(ItemStack originalMug) {
        ResourceLocation drink = ForgeRegistries.ITEMS.getKey((Item) (Object) this);
        if (drink == null || !drink.getNamespace().equals("brewery")) {
            return originalMug;
        }
        return switch (drink.getPath()) {
            case "beer_barley", "beer_haley", "beer_hops", "beer_nettle", "beer_oat", "beer_wheat" -> {
                Item tankard = ForgeRegistries.ITEMS.getValue(FRMC_TANKARD);
                yield tankard == null || tankard == Items.AIR ? originalMug : new ItemStack(tankard);
            }
            default -> originalMug;
        };
    }
}
