package com.y271727uy.FRMC.mixin.oculus.perf;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import net.irisshaders.iris.shaderpack.programs.ComputeSource;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

@Mixin(value = ProgramSet.class, remap = false)
public abstract class ProgramSetParallelMixin {
    @Unique
    private static final int FRMC$ARRAY_LENGTH = 100;

    @Unique
    private static final ExecutorService FRMC$LOADER_POOL = Executors.newFixedThreadPool(
        Math.min(10, Math.max(2, Runtime.getRuntime().availableProcessors())),
        new java.util.concurrent.ThreadFactory() {
            private final AtomicInteger counter = new AtomicInteger(1);

            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "FRMC-ShaderLoader-" + counter.getAndIncrement());
                t.setDaemon(true);
                return t;
            }
        }
    );

    @Shadow
    private static ProgramSource readProgramSource(
        AbsolutePackPath directory,
        Function<AbsolutePackPath, String> sourceProvider,
        String program,
        ProgramSet programSet,
        ShaderProperties properties,
        boolean readTesselation
    ) {
        throw new AssertionError();
    }

    @Shadow
    private static ComputeSource readComputeSource(
        AbsolutePackPath directory,
        Function<AbsolutePackPath, String> sourceProvider,
        String program,
        ProgramSet programSet,
        ShaderProperties properties
    ) {
        throw new AssertionError();
    }

    @Inject(
        method = "readProgramArray(Lnet/irisshaders/iris/shaderpack/include/AbsolutePackPath;Ljava/util/function/Function;Ljava/lang/String;Lnet/irisshaders/iris/shaderpack/properties/ShaderProperties;Z)[Lnet/irisshaders/iris/shaderpack/programs/ProgramSource;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void frmc$readProgramArrayParallel(
        AbsolutePackPath directory,
        Function<AbsolutePackPath, String> sourceProvider,
        String name,
        ShaderProperties properties,
        boolean readTesselation,
        CallbackInfoReturnable<ProgramSource[]> cir
    ) {
        if (!EmbeddiumPortConfig.oculusParallelProgramLoad()) {
            return;
        }
        ProgramSet self = (ProgramSet) (Object) this;
        ProgramSource[] programs = new ProgramSource[FRMC$ARRAY_LENGTH];
        List<CompletableFuture<Void>> futures = new ArrayList<>(FRMC$ARRAY_LENGTH);

        for (int i = 0; i < FRMC$ARRAY_LENGTH; i++) {
            final int index = i;
            String suffix = i == 0 ? "" : Integer.toString(i);
            futures.add(CompletableFuture.runAsync(
                () -> programs[index] = readProgramSource(directory, sourceProvider, name + suffix, self, properties, readTesselation),
                FRMC$LOADER_POOL
            ));
        }

        frmc$awaitAll(futures);
        cir.setReturnValue(programs);
    }

    @Inject(
        method = "readProgramArray(Lnet/irisshaders/iris/shaderpack/include/AbsolutePackPath;Ljava/util/function/Function;Ljava/lang/String;Lnet/irisshaders/iris/shaderpack/properties/ShaderProperties;)[Lnet/irisshaders/iris/shaderpack/programs/ComputeSource;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void frmc$readComputeProgramArrayParallel(
        AbsolutePackPath directory,
        Function<AbsolutePackPath, String> sourceProvider,
        String name,
        ShaderProperties properties,
        CallbackInfoReturnable<ComputeSource[]> cir
    ) {
        if (!EmbeddiumPortConfig.oculusParallelProgramLoad()) {
            return;
        }
        ProgramSet self = (ProgramSet) (Object) this;
        ComputeSource[] programs = new ComputeSource[FRMC$ARRAY_LENGTH];
        List<CompletableFuture<Void>> futures = new ArrayList<>(FRMC$ARRAY_LENGTH);

        for (int i = 0; i < FRMC$ARRAY_LENGTH; i++) {
            final int index = i;
            String suffix = i == 0 ? "" : Integer.toString(i);
            futures.add(CompletableFuture.runAsync(
                () -> programs[index] = readComputeSource(directory, sourceProvider, name + suffix, self, properties),
                FRMC$LOADER_POOL
            ));
        }

        frmc$awaitAll(futures);
        cir.setReturnValue(programs);
    }

    @Unique
    private static void frmc$awaitAll(List<CompletableFuture<Void>> futures) {
        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        } catch (CompletionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException re) {
                throw re;
            }
            if (cause instanceof Error err) {
                throw err;
            }
            throw e;
        }
    }
}
