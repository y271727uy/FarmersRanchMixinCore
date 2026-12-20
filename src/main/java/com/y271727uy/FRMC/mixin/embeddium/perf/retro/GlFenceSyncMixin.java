package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import me.jellysquid.mods.sodium.client.gl.sync.GlFence;
import org.lwjgl.opengl.GL32C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GlFence.class, remap = false)
public abstract class GlFenceSyncMixin {
    @WrapOperation(
        method = "sync(J)V",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL32C;glWaitSync(JIJ)V"),
        require = 0
    )
    private void frmc$useClientWaitSync(long sync, int flags, long timeout, Operation<Void> original) {
        if (!EmbeddiumPortConfig.glSyncAndMemorySafetyFixes()) {
            original.call(sync, flags, timeout);
            return;
        }
        GL32C.glClientWaitSync(sync, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, timeout);
    }
}
