package com.y271727uy.FRMC.mixin.oculus.flywheel.flw;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.irisshaders.iris.vertices.BlockSensitiveBufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.engine_room.flywheel.lib.model.baked.MeshEmitter", remap = false)
public abstract class MeshEmitterMixin implements VertexConsumer, BlockSensitiveBufferBuilder {
    @Shadow
    private BufferBuilder bufferBuilder;

    @Unique
    private int frmc$currentBlock = -1;
    @Unique
    private short frmc$currentRenderType = -1;
    @Unique
    private int frmc$currentLocalPosX;
    @Unique
    private int frmc$currentLocalPosY;
    @Unique
    private int frmc$currentLocalPosZ;

    @Inject(method = "prepareForGeometry(Z)V", at = @At("TAIL"))
    private void frmc$prepareForGeometry(boolean shade, CallbackInfo ci) {
        if (this.bufferBuilder instanceof BlockSensitiveBufferBuilder blockSensitiveBufferBuilder) {
            blockSensitiveBufferBuilder.beginBlock(
                (short) this.frmc$currentBlock,
                this.frmc$currentRenderType,
                this.frmc$currentLocalPosX,
                this.frmc$currentLocalPosY,
                this.frmc$currentLocalPosZ
            );
        }
    }

    @Override
    public void beginBlock(short block, short renderType, int localPosX, int localPosY, int localPosZ) {
        this.frmc$currentBlock = block;
        this.frmc$currentRenderType = renderType;
        this.frmc$currentLocalPosX = localPosX;
        this.frmc$currentLocalPosY = localPosY;
        this.frmc$currentLocalPosZ = localPosZ;
    }

    @Override
    public void endBlock() {
        this.frmc$currentBlock = -1;
        this.frmc$currentRenderType = -1;
        this.frmc$currentLocalPosX = 0;
        this.frmc$currentLocalPosY = 0;
        this.frmc$currentLocalPosZ = 0;
        if (this.bufferBuilder instanceof BlockSensitiveBufferBuilder blockSensitiveBufferBuilder) {
            blockSensitiveBufferBuilder.endBlock();
        }
    }
}
