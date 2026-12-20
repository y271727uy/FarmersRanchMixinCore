package com.y271727uy.FRMC.mixin.oculus.flywheel.flw;

import com.y271727uy.FRMC.integration.oculus.flywheel.IrisFlwCompat;
import com.y271727uy.FRMC.integration.oculus.flywheel.backend.IrisInstancingPrograms;
import dev.engine_room.flywheel.backend.compile.FlwPrograms;
import dev.engine_room.flywheel.backend.glsl.ShaderSources;
import dev.engine_room.flywheel.backend.glsl.SourceComponent;
import dev.engine_room.flywheel.backend.glsl.SourceFile;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FlwPrograms.class, remap = false)
public class FlwProgramsMixin {
    @Final
    @Shadow
    private static ResourceLocation COMPONENTS_HEADER_FRAG;

    @Shadow
    public static ShaderSources SOURCES;

    @Inject(method = "reload", at = @At("TAIL"))
    private static void frmc$reloadIrisFlwPrograms(ResourceManager resourceManager, CallbackInfo ci) {
        IrisInstancingPrograms.setInstance(null);
        if (!IrisFlwCompat.isEnabled() || SOURCES == null) {
            return;
        }
        SourceFile fragmentComponentsHeader = SOURCES.get(COMPONENTS_HEADER_FRAG);
        List<SourceComponent> vertexComponents = List.of();
        List<SourceComponent> fragmentComponents = List.of(fragmentComponentsHeader);
        IrisInstancingPrograms.reload(SOURCES, vertexComponents, fragmentComponents);
    }
}
