package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.y271727uy.FRMC.integration.embeddium.perf.FrustumPlanesExtractor;
import me.jellysquid.mods.sodium.client.render.viewport.frustum.SimpleFrustum;
import org.joml.FrustumIntersection;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SimpleFrustum.class, remap = false)
public abstract class SimpleFrustumUnrollMixin {
    @Unique
    private boolean frmc$unrolled;
    @Unique
    private float frmc$nxX, frmc$nxY, frmc$nxZ, frmc$nxW;
    @Unique
    private float frmc$pxX, frmc$pxY, frmc$pxZ, frmc$pxW;
    @Unique
    private float frmc$nyX, frmc$nyY, frmc$nyZ, frmc$nyW;
    @Unique
    private float frmc$pyX, frmc$pyY, frmc$pyZ, frmc$pyW;
    @Unique
    private float frmc$nzX, frmc$nzY, frmc$nzZ, frmc$nzW;
    @Unique
    private float frmc$pzX, frmc$pzY, frmc$pzZ, frmc$pzW;

    @Inject(method = "<init>(Lorg/joml/FrustumIntersection;)V", at = @At("RETURN"), require = 0)
    private void frmc$cachePlanes(FrustumIntersection frustum, CallbackInfo ci) {
        if (!EmbeddiumPortConfig.simpleFrustumUnroll()) {
            return;
        }
        Vector4f[] planes = FrustumPlanesExtractor.extract(frustum);
        if (planes == null || planes.length < 6) {
            return;
        }
        Vector4f nx = planes[FrustumIntersection.PLANE_NX];
        Vector4f px = planes[FrustumIntersection.PLANE_PX];
        Vector4f ny = planes[FrustumIntersection.PLANE_NY];
        Vector4f py = planes[FrustumIntersection.PLANE_PY];
        Vector4f nz = planes[FrustumIntersection.PLANE_NZ];
        Vector4f pz = planes[FrustumIntersection.PLANE_PZ];

        this.frmc$nxX = nx.x; this.frmc$nxY = nx.y; this.frmc$nxZ = nx.z; this.frmc$nxW = nx.w;
        this.frmc$pxX = px.x; this.frmc$pxY = px.y; this.frmc$pxZ = px.z; this.frmc$pxW = px.w;
        this.frmc$nyX = ny.x; this.frmc$nyY = ny.y; this.frmc$nyZ = ny.z; this.frmc$nyW = ny.w;
        this.frmc$pyX = py.x; this.frmc$pyY = py.y; this.frmc$pyZ = py.z; this.frmc$pyW = py.w;
        this.frmc$nzX = nz.x; this.frmc$nzY = nz.y; this.frmc$nzZ = nz.z; this.frmc$nzW = nz.w;
        this.frmc$pzX = pz.x; this.frmc$pzY = pz.y; this.frmc$pzZ = pz.z; this.frmc$pzW = pz.w;
        this.frmc$unrolled = true;
    }

    @Inject(method = "testAab(FFFFFF)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void frmc$testAabUnrolled(
        float minX, float minY, float minZ,
        float maxX, float maxY, float maxZ,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (!this.frmc$unrolled || !EmbeddiumPortConfig.simpleFrustumUnroll()) {
            return;
        }
        boolean visible =
            this.frmc$nxX * (this.frmc$nxX < 0 ? minX : maxX)
                + this.frmc$nxY * (this.frmc$nxY < 0 ? minY : maxY)
                + this.frmc$nxZ * (this.frmc$nxZ < 0 ? minZ : maxZ) >= -this.frmc$nxW
            && this.frmc$pxX * (this.frmc$pxX < 0 ? minX : maxX)
                + this.frmc$pxY * (this.frmc$pxY < 0 ? minY : maxY)
                + this.frmc$pxZ * (this.frmc$pxZ < 0 ? minZ : maxZ) >= -this.frmc$pxW
            && this.frmc$nyX * (this.frmc$nyX < 0 ? minX : maxX)
                + this.frmc$nyY * (this.frmc$nyY < 0 ? minY : maxY)
                + this.frmc$nyZ * (this.frmc$nyZ < 0 ? minZ : maxZ) >= -this.frmc$nyW
            && this.frmc$pyX * (this.frmc$pyX < 0 ? minX : maxX)
                + this.frmc$pyY * (this.frmc$pyY < 0 ? minY : maxY)
                + this.frmc$pyZ * (this.frmc$pyZ < 0 ? minZ : maxZ) >= -this.frmc$pyW
            && this.frmc$nzX * (this.frmc$nzX < 0 ? minX : maxX)
                + this.frmc$nzY * (this.frmc$nzY < 0 ? minY : maxY)
                + this.frmc$nzZ * (this.frmc$nzZ < 0 ? minZ : maxZ) >= -this.frmc$nzW
            && this.frmc$pzX * (this.frmc$pzX < 0 ? minX : maxX)
                + this.frmc$pzY * (this.frmc$pzY < 0 ? minY : maxY)
                + this.frmc$pzZ * (this.frmc$pzZ < 0 ? minZ : maxZ) >= -this.frmc$pzW;
        cir.setReturnValue(visible);
    }
}
