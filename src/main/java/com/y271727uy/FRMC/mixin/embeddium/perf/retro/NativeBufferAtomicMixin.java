package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import me.jellysquid.mods.sodium.client.util.NativeBuffer;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicLong;

@Mixin(value = NativeBuffer.class, remap = false)
public abstract class NativeBufferAtomicMixin {
    @Unique
    private static final Logger FRMC$LOGGER = LogUtils.getLogger();
    @Unique
    private static final AtomicLong FRMC$ALLOCATED = new AtomicLong();
    @Unique
    private static MethodHandle frmc$lengthGetter;
    @Unique
    private static boolean frmc$lengthLookupFailed;

    @Inject(
        method = "allocate(I)Lme/jellysquid/mods/sodium/client/util/NativeBuffer$BufferReference;",
        at = @At("RETURN"),
        require = 0
    )
    private static void frmc$recordAllocate(int size, CallbackInfoReturnable<?> cir) {
        FRMC$ALLOCATED.addAndGet(size);
    }

    @Inject(
        method = "deallocate(Lme/jellysquid/mods/sodium/client/util/NativeBuffer$BufferReference;)V",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/system/MemoryUtil;nmemFree(J)V"),
        require = 0
    )
    private static void frmc$recordDeallocate(@Coerce Object ref, CallbackInfo ci) {
        MethodHandle getter = frmc$getLengthGetter(ref);
        if (getter == null) {
            return;
        }
        try {
            int length = (int) getter.invoke(ref);
            FRMC$ALLOCATED.addAndGet(-length);
        } catch (Throwable t) {
            frmc$lengthLookupFailed = true;
            FRMC$LOGGER.warn("[FRMC] Failed to read NativeBuffer$BufferReference.length: {}", t.getMessage());
        }
    }

    @ModifyReturnValue(method = "getTotalAllocated()J", at = @At("RETURN"), require = 0)
    private static long frmc$getAtomicTotalAllocated(long original) {
        if (!EmbeddiumPortConfig.glSyncAndMemorySafetyFixes() || frmc$lengthLookupFailed) {
            return original;
        }
        return FRMC$ALLOCATED.get();
    }

    @Unique
    private static MethodHandle frmc$getLengthGetter(Object ref) {
        if (frmc$lengthGetter != null) {
            return frmc$lengthGetter;
        }
        if (frmc$lengthLookupFailed || ref == null) {
            return null;
        }
        try {
            Field field = ref.getClass().getDeclaredField("length");
            field.setAccessible(true);
            frmc$lengthGetter = MethodHandles.lookup().unreflectGetter(field);
            return frmc$lengthGetter;
        } catch (Throwable t) {
            frmc$lengthLookupFailed = true;
            FRMC$LOGGER.warn("[FRMC] Failed to resolve NativeBuffer$BufferReference.length: {}", t.getMessage());
            return null;
        }
    }
}
