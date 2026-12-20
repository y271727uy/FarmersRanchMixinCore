package com.y271727uy.FRMC.mixin.oculus.flywheel.flw;

import com.y271727uy.FRMC.integration.oculus.flywheel.IrisFlwCompat;
import com.y271727uy.FRMC.integration.oculus.flywheel.backend.model.IrisExtVertexView;
import dev.engine_room.flywheel.backend.engine.MeshPool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MeshPool.PooledMesh.class, remap = false)
public abstract class PooledMeshMixin {
    @Shadow
    public abstract int vertexCount();

    @Inject(method = "byteSize", at = @At("HEAD"), cancellable = true)
    private void frmc$extendedByteSize(CallbackInfoReturnable<Integer> cir) {
        if (IrisFlwCompat.isUsingExtendedVertexFormat()) {
            cir.setReturnValue((int) (IrisExtVertexView.STRIDE * this.vertexCount()));
        }
    }
}
