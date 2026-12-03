package com.y271727uy.FRMC.mixin.xaero.worldmap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import xaero.common.minimap.waypoints.WaypointWorld;
import xaero.map.mods.SupportXaeroMinimap;

/** 供 {@code XaeroWorldMapClientRelease} 在登出时清掉鼠标悬停/右键记下的旧路径点世界。 */
@Mixin(value = SupportXaeroMinimap.class, remap = false)
public interface SupportXaeroMinimapAccessor {
    @Accessor(value = "mouseBlockWaypointWorld", remap = false)
    void frmc$setMouseBlockWaypointWorld(WaypointWorld world);

    @Accessor(value = "rightClickWaypointWorld", remap = false)
    void frmc$setRightClickWaypointWorld(WaypointWorld world);
}
