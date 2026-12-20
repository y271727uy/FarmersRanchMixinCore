package com.y271727uy.FRMC.mixin.oculus.flywheel.flw;

import dev.engine_room.flywheel.backend.compile.core.Compilation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = Compilation.class, remap = false)
public interface FlwCompilationAccessor {
    @Accessor("generatedSource")
    StringBuilder frmc$getGeneratedSource();

    @Accessor("fullSource")
    StringBuilder frmc$getFullSource();

    @Invoker("dumpSource")
    static void frmc$invokeDumpSource(String source, String fileName) {
        throw new AssertionError();
    }
}
