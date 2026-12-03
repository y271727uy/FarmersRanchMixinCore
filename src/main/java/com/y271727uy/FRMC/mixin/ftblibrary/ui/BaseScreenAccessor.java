package com.y271727uy.FRMC.mixin.ftblibrary.ui;

import dev.ftb.mods.ftblibrary.ui.BaseScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 供 {@code FtbLibraryClientRelease} 清掉 {@code GuiHelper.BLANK_GUI} 的 {@code prevScreen}（字段是 private final）。 */
@Mixin(value = BaseScreen.class, remap = false)
public interface BaseScreenAccessor {
    @Mutable
    @Accessor(value = "prevScreen", remap = false)
    void frmc$setPrevScreen(Screen screen);
}
