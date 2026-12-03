package com.y271727uy.FRMC.mixin.fastchunkgen;

import com.mojang.datafixers.types.Type;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Forge compatibility for FastChunkGen's DFU redirect (0.34 and 0.40).
 *
 * FastChunkGen redirects {@link CompletableFuture#join()} in DFU's bootstrap-loaded
 * {@code Type} class to its mod class {@code CFUtil}. That owner is not guaranteed to be visible
 * from DFU's class loader on Forge, so wait on the future without referencing any mod class.
 * {@code future.get()} already blocks through {@code ForkJoinPool.managedBlock} on JDK 17,
 * which is the starvation protection {@code CFUtil.join} provides.
 *
 * <p>FastChunkGen's own redirect is removed from its config before it is prepared
 * ({@code FastChunkGenDfuMixinRemoval}); with both present, its required redirect failed against
 * this one and the whole {@code Type} transform was discarded.
 */
@Mixin(value = Type.class, priority = 2000)
public abstract class TypeMixin {
    @Redirect(
        method = "rewrite",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;join()Ljava/lang/Object;",
            remap = false
        ),
        remap = false
    )
    private <T> T frmc$useBootstrapVisibleJoin(CompletableFuture<T> future) {
        try {
            return future.get();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new CompletionException(exception);
        } catch (ExecutionException exception) {
            throw new CompletionException(exception.getCause());
        }
    }
}
