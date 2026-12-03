package com.y271727uy.FRMC.mixin.xaero.minimap;

import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.common.minimap.write.MinimapWriter;

/**
 * {@code MinimapSession.close()} → {@code MinimapProcessor.cleanup()} → {@code MinimapWriter.cleanup()} 不会清掉
 * {@code prevWorld}；而世界地图的 {@code SupportXaeroMinimap} 仍拉着旧会话的这串对象，于是旧 ClientLevel 一直活着。
 *
 * <p>{@code prevWorld} 只在 {@code onRender()} 里用到：一次引用比较、一次赋值。置为 null 后下次渲染会走一遍
 * 和换世界时完全相同的重置。
 */
@Mixin(value = MinimapWriter.class, remap = false)
public abstract class MinimapWriterReleaseMixin {
    @Shadow private Level prevWorld;

    @Inject(method = "cleanup", at = @At("TAIL"), remap = false, require = 1)
    private void frmc$releasePrevWorld(CallbackInfo ci) {
        prevWorld = null;
    }
}
