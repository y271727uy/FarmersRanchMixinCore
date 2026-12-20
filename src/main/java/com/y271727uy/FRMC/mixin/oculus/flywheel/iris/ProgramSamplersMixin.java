package com.y271727uy.FRMC.mixin.oculus.flywheel.iris;

import com.y271727uy.FRMC.integration.oculus.flywheel.IrisFlwCompat;
import dev.engine_room.flywheel.backend.Samplers;
import java.util.HashSet;
import java.util.Set;
import net.irisshaders.iris.gl.program.ProgramSamplers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = ProgramSamplers.class, remap = false)
public class ProgramSamplersMixin {
    @ModifyVariable(method = "builder", at = @At("LOAD"), argsOnly = true)
    private static Set<Integer> frmc$reserveFlywheelTextureUnits(Set<Integer> original) {
        if (!IrisFlwCompat.isEnabled()) {
            return original;
        }
        Set<Integer> reservedTextureUnits = new HashSet<>(original);
        reservedTextureUnits.add(Samplers.LIGHT_LUT.number);
        reservedTextureUnits.add(Samplers.LIGHT_SECTIONS.number);
        return reservedTextureUnits;
    }
}
