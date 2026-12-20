package com.y271727uy.FRMC.mixin.oculus.perf;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.y271727uy.FRMC.integration.oculus.perf.ShadowEntityCuller;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ShadowRenderer.class, remap = false)
public abstract class ShadowRendererEntityCullMixin {
    @Shadow
    private boolean packHasVoxelization;

    @Shadow
    @Final
    private float halfPlaneLength;

    @Shadow
    @Final
    private int resolution;

    @Shadow
    @Final
    private Float fov;

    @Unique
    private final BlockPos.MutableBlockPos frmc$skyLightProbePos = new BlockPos.MutableBlockPos();

    @ModifyExpressionValue(
        method = "renderEntities(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;FLnet/minecraft/client/renderer/culling/Frustum;DDD)I",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z",
            remap = true
        ),
        require = 0
    )
    private boolean frmc$cullShadowEntity(
        boolean original,
        @Local Entity entity,
        @Local(argsOnly = true, ordinal = 0) double camX,
        @Local(argsOnly = true, ordinal = 1) double camY,
        @Local(argsOnly = true, ordinal = 2) double camZ
    ) {
        if (!original || !ShadowEntityCuller.isEntityCullingEnabled()) {
            return original;
        }
        return !ShadowEntityCuller.shouldCullShadowEntity(
            entity,
            Minecraft.getInstance().level,
            camX,
            camY,
            camZ,
            this.packHasVoxelization,
            this.fov == null,
            this.halfPlaneLength,
            this.resolution,
            this.frmc$skyLightProbePos
        );
    }
}
