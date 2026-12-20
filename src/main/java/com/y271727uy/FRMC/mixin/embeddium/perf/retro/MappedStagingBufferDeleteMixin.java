package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import it.unimi.dsi.fastutil.PriorityQueue;
import me.jellysquid.mods.sodium.client.gl.arena.staging.MappedStagingBuffer;
import me.jellysquid.mods.sodium.client.gl.device.CommandList;
import me.jellysquid.mods.sodium.client.gl.sync.GlFence;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;

@Mixin(value = MappedStagingBuffer.class, remap = false)
public abstract class MappedStagingBufferDeleteMixin {
    @Unique
    private static final Logger FRMC$LOGGER = LogUtils.getLogger();
    @Unique
    private static MethodHandle frmc$fenceGetter;
    @Unique
    private static boolean frmc$fenceLookupFailed;

    @Shadow
    @Final
    private PriorityQueue<?> fencedRegions;

    @Inject(method = "delete(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;)V", at = @At("HEAD"), require = 0)
    private void frmc$deleteRemainingFences(CommandList commandList, CallbackInfo ci) {
        if (!EmbeddiumPortConfig.glSyncAndMemorySafetyFixes() || this.fencedRegions.isEmpty()) {
            return;
        }
        MethodHandle getter = frmc$getFenceGetter();
        if (getter == null) {
            return;
        }
        while (!this.fencedRegions.isEmpty()) {
            Object region = this.fencedRegions.dequeue();
            try {
                GlFence fence = (GlFence) getter.invoke(region);
                if (fence != null) {
                    fence.delete();
                }
            } catch (Throwable t) {
                frmc$fenceLookupFailed = true;
                FRMC$LOGGER.warn("[FRMC] Failed to delete fenced staging region fence: {}", t.getMessage());
                break;
            }
        }
        this.fencedRegions.clear();
    }

    @Unique
    private static MethodHandle frmc$getFenceGetter() {
        if (frmc$fenceGetter != null) {
            return frmc$fenceGetter;
        }
        if (frmc$fenceLookupFailed) {
            return null;
        }
        try {
            Class<?> regionClass = Class.forName(
                "me.jellysquid.mods.sodium.client.gl.arena.staging.MappedStagingBuffer$FencedMemoryRegion"
            );
            Method method = regionClass.getDeclaredMethod("fence");
            method.setAccessible(true);
            frmc$fenceGetter = MethodHandles.lookup().unreflect(method);
            return frmc$fenceGetter;
        } catch (Throwable t) {
            frmc$fenceLookupFailed = true;
            FRMC$LOGGER.warn("[FRMC] Failed to resolve FencedMemoryRegion.fence(), skipping fence cleanup: {}", t.getMessage());
            return null;
        }
    }
}
