package com.y271727uy.FRMC.mixin.oculus.flywheel.flw;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.y271727uy.FRMC.integration.oculus.flywheel.IrisFlwCompat;
import com.y271727uy.FRMC.integration.oculus.flywheel.backend.model.IrisExtVertexView;
import com.y271727uy.FRMC.integration.oculus.flywheel.backend.model.IrisVertexReader;
import dev.engine_room.flywheel.lib.memory.MemoryBlock;
import dev.engine_room.flywheel.lib.model.SimpleQuadMesh;
import java.nio.ByteBuffer;
import javax.annotation.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "dev.engine_room.flywheel.lib.model.baked.MeshHelper", remap = false)
public class MeshHelperMixin {
    @Inject(method = "blockVerticesToMesh", at = @At("HEAD"), cancellable = true)
    private static void frmc$blockVerticesToMesh(
        BufferBuilder.RenderedBuffer buffer,
        @Nullable String meshDescriptor,
        CallbackInfoReturnable<SimpleQuadMesh> cir
    ) {
        if (!IrisFlwCompat.isUsingExtendedVertexFormat()) {
            return;
        }
        BufferBuilder.DrawState drawState = buffer.drawState();
        int vertexCount = drawState.vertexCount();
        IrisExtVertexView vertexView = new IrisExtVertexView();
        long dstStride = vertexView.stride();
        ByteBuffer src = buffer.vertexBuffer();
        MemoryBlock dst = MemoryBlock.mallocTracked(vertexCount * dstStride);
        long srcPtr = MemoryUtil.memAddress(src);
        long dstPtr = dst.ptr();
        vertexView.ptr(dstPtr);
        vertexView.vertexCount(vertexCount);
        vertexView.nativeMemoryOwner(dst);
        IrisVertexReader vertexReader = new IrisVertexReader(srcPtr, vertexCount);
        vertexReader.writeAll(vertexView);
        vertexView.readAllExtended(vertexReader);
        cir.setReturnValue(new SimpleQuadMesh(vertexView, meshDescriptor));
    }
}
