package com.y271727uy.FRMC.integration.oculus.flywheel.backend;

import com.y271727uy.FRMC.integration.oculus.flywheel.IrisFlwCompat;
import dev.engine_room.flywheel.api.backend.Backend;
import dev.engine_room.flywheel.backend.engine.EngineImpl;
import dev.engine_room.flywheel.backend.gl.GlCompat;
import dev.engine_room.flywheel.lib.backend.SimpleBackend;
import dev.engine_room.flywheel.lib.util.ShadersModHelper;
import net.minecraft.resources.ResourceLocation;

public final class IrisFlwBackends {
    public static final Backend INSTANCING = SimpleBackend.builder()
        .engineFactory(level -> new EngineImpl(level, new IrisInstancedDrawManager(IrisInstancingPrograms.get()), 256))
        .priority(2000)
        .supported(() -> IrisFlwCompat.isEnabled()
            && GlCompat.SUPPORTS_INSTANCING
            && IrisInstancingPrograms.allLoaded()
            && ShadersModHelper.isShaderPackInUse())
        .register(new ResourceLocation(IrisFlwCompat.NAMESPACE, "iris_instancing"));

    private IrisFlwBackends() {
    }

    public static void init() {
        IrisFlwCompat.LOGGER.info("IrisFLW backends initialized: {}", INSTANCING);
    }
}
