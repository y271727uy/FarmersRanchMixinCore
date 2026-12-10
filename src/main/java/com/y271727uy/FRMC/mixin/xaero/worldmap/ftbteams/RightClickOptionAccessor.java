package com.y271727uy.FRMC.mixin.xaero.worldmap.ftbteams;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

@Mixin(value = RightClickOption.class, remap = false)
public interface RightClickOptionAccessor {
    @Accessor(value = "name", remap = false)
    String frmc$getNameKey();
}
