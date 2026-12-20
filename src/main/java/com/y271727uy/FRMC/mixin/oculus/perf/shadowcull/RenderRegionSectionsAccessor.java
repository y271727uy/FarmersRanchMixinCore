package com.y271727uy.FRMC.mixin.oculus.perf.shadowcull;

import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = RenderRegion.class, remap = false)
public interface RenderRegionSectionsAccessor {
    @Accessor("sections")
    RenderSection[] frmc$getSections();
}
