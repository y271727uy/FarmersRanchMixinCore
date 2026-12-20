package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import me.jellysquid.mods.sodium.client.gl.arena.GlBufferArena;
import me.jellysquid.mods.sodium.client.gl.device.CommandList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GlBufferArena.class, remap = false)
public abstract class GlBufferArenaCapacityMixin {
    @Shadow
    @Final
    private int stride;
    @Shadow
    private int capacity;
    @Shadow
    private int used;

    @WrapOperation(
        method = "ensureCapacity(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;I)V",
        at = @At(
            value = "INVOKE",
            target = "Lme/jellysquid/mods/sodium/client/gl/arena/GlBufferArena;resize(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;I)V"
        ),
        require = 0
    )
    private void frmc$guardCapacityOverflow(
        GlBufferArena instance,
        CommandList commandList,
        int newCapacity,
        Operation<Void> original
    ) {
        if (!EmbeddiumPortConfig.glSyncAndMemorySafetyFixes()) {
            original.call(instance, commandList, newCapacity);
            return;
        }

        int elementStride = Math.max(1, this.stride);
        int maxElements = Integer.MAX_VALUE / elementStride;
        int safeCapacity = newCapacity;
        if (safeCapacity < this.capacity || safeCapacity <= this.used) {
            safeCapacity = maxElements;
        } else if ((long) safeCapacity * elementStride > Integer.MAX_VALUE && this.used < maxElements) {
            safeCapacity = Math.max(this.used + 1, maxElements);
        }

        original.call(instance, commandList, safeCapacity);
    }
}
