package com.y271727uy.FRMC.mixin.sophisticatedcore.client;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.p3pp3rf1y.sophisticatedcore.client.LinkerCraftingDiagnostics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 供 {@code SophisticatedCoreClientRelease} 在登出时清掉静态的 {@code lastRequestedMenu}。 */
@Mixin(value = LinkerCraftingDiagnostics.class, remap = false)
public interface LinkerCraftingDiagnosticsAccessor {
    @Accessor(value = "lastRequestedMenu", remap = false)
    static void frmc$setLastRequestedMenu(AbstractContainerMenu menu) {
        throw new AssertionError();
    }
}
