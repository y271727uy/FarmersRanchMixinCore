package com.y271727uy.FRMC.mixin.xaero.minimap;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.radar.RadarSession;
import xaero.hud.minimap.radar.state.RadarList;

/**
 * 退出世界时 {@code MinimapSession.close()} 不会清雷达状态，而全局的 {@code RadarRenderer.radarSession}
 * 和 {@code RadarRenderProvider.entityLists} 仍指着这个已关闭会话的雷达，于是：
 * <ul>
 *   <li>{@code RadarState.radarLists} 里每个列表的实体（上个世界的全部客户端实体）；</li>
 *   <li>{@code RadarStateUpdater.lastRenderEntity}（上个世界的 LocalPlayer）</li>
 * </ul>
 * 一直活着，并经实体的 {@code level} 拖住旧 ClientLevel，直到进下一个世界被覆盖。
 *
 * <p>会话关闭后这份状态不会再被渲染，用 Xaero 自己的公开方法清空即可：{@code RadarList.clearEntities()}
 * 就是 {@code entities.clear()}，雷达每次更新本来也会先清再填；{@code setLastRenderViewEntity} 只是赋值。
 */
@Mixin(value = MinimapSession.class, remap = false)
public abstract class MinimapSessionRadarReleaseMixin {
    @Shadow @Final private RadarSession radarSession;

    @Inject(method = "close", at = @At("TAIL"), remap = false, require = 1)
    private void frmc$releaseRadarState(CallbackInfo ci) {
        if (radarSession == null) {
            return;
        }
        for (RadarList list : radarSession.getState().getRadarLists()) {
            list.clearEntities();
        }
        radarSession.getStateUpdater().setLastRenderViewEntity(null);
    }
}
