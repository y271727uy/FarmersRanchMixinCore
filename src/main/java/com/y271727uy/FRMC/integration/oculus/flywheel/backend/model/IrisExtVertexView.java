package com.y271727uy.FRMC.integration.oculus.flywheel.backend.model;

import com.y271727uy.FRMC.integration.oculus.flywheel.backend.IrisInternalVertex;
import dev.engine_room.flywheel.lib.math.DataPacker;
import dev.engine_room.flywheel.lib.vertex.AbstractVertexView;
import net.irisshaders.iris.vertices.NormI8;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector2i;
import org.lwjgl.system.MemoryUtil;

public class IrisExtVertexView extends AbstractVertexView {
    public static final long STRIDE = IrisInternalVertex.EXT_STRIDE;

    public void readAllExtended(IrisVertexReader src) {
        for (int i = 0; i < this.vertexCount; i++) {
            float midU = src.midU(i);
            float midV = src.midV(i);
            int tangent = repackTangent(src.getTangent(i));
            int midBlock = repackMidBlock(src.getMidBlock(i));
            Vector2i mcEntity = src.mcEntity(i);
            short entityX = (short) mcEntity.x;
            short entityY = (short) mcEntity.y;
            this.midU(i, midU);
            this.midV(i, midV);
            this.packedTangent(i, tangent);
            this.packedMidBlock(i, midBlock);
            this.mcEntityX(i, entityX);
            this.mcEntityY(i, entityY);
        }
    }

    @Override
    public long stride() {
        return IrisInternalVertex.EXT_STRIDE;
    }

    @Override
    public float x(int index) {
        return MemoryUtil.memGetFloat(this.ptr + index * STRIDE);
    }

    @Override
    public float y(int index) {
        return MemoryUtil.memGetFloat(this.ptr + index * STRIDE + 4L);
    }

    @Override
    public float z(int index) {
        return MemoryUtil.memGetFloat(this.ptr + index * STRIDE + 8L);
    }

    @Override
    public float r(int index) {
        return DataPacker.unpackNormU8(MemoryUtil.memGetByte(this.ptr + index * STRIDE + 12L));
    }

    @Override
    public float g(int index) {
        return DataPacker.unpackNormU8(MemoryUtil.memGetByte(this.ptr + index * STRIDE + 13L));
    }

    @Override
    public float b(int index) {
        return DataPacker.unpackNormU8(MemoryUtil.memGetByte(this.ptr + index * STRIDE + 14L));
    }

    @Override
    public float a(int index) {
        return DataPacker.unpackNormU8(MemoryUtil.memGetByte(this.ptr + index * STRIDE + 15L));
    }

    @Override
    public float u(int index) {
        return MemoryUtil.memGetFloat(this.ptr + index * STRIDE + 16L);
    }

    @Override
    public float v(int index) {
        return MemoryUtil.memGetFloat(this.ptr + index * STRIDE + 20L);
    }

    @Override
    public int overlay(int i) {
        return OverlayTexture.NO_OVERLAY;
    }

    @Override
    public int light(int index) {
        return MemoryUtil.memGetInt(this.ptr + index * STRIDE + 24L);
    }

    @Override
    public float normalX(int index) {
        return DataPacker.unpackNormI8(MemoryUtil.memGetByte(this.ptr + index * STRIDE + 28L));
    }

    @Override
    public float normalY(int index) {
        return DataPacker.unpackNormI8(MemoryUtil.memGetByte(this.ptr + index * STRIDE + 29L));
    }

    @Override
    public float normalZ(int index) {
        return DataPacker.unpackNormI8(MemoryUtil.memGetByte(this.ptr + index * STRIDE + 30L));
    }

    @Override
    public void x(int index, float x) {
        MemoryUtil.memPutFloat(this.ptr + index * STRIDE, x);
    }

    @Override
    public void y(int index, float y) {
        MemoryUtil.memPutFloat(this.ptr + index * STRIDE + 4L, y);
    }

    @Override
    public void z(int index, float z) {
        MemoryUtil.memPutFloat(this.ptr + index * STRIDE + 8L, z);
    }

    @Override
    public void r(int index, float r) {
        MemoryUtil.memPutByte(this.ptr + index * STRIDE + 12L, DataPacker.packNormU8(r));
    }

    @Override
    public void g(int index, float g) {
        MemoryUtil.memPutByte(this.ptr + index * STRIDE + 13L, DataPacker.packNormU8(g));
    }

    @Override
    public void b(int index, float b) {
        MemoryUtil.memPutByte(this.ptr + index * STRIDE + 14L, DataPacker.packNormU8(b));
    }

    @Override
    public void a(int index, float a) {
        MemoryUtil.memPutByte(this.ptr + index * STRIDE + 15L, DataPacker.packNormU8(a));
    }

    @Override
    public void u(int index, float u) {
        MemoryUtil.memPutFloat(this.ptr + index * STRIDE + 16L, u);
    }

    @Override
    public void v(int index, float v) {
        MemoryUtil.memPutFloat(this.ptr + index * STRIDE + 20L, v);
    }

    @Override
    public void overlay(int index, int overlay) {
    }

    @Override
    public void light(int index, int light) {
        MemoryUtil.memPutInt(this.ptr + index * STRIDE + 24L, light);
    }

    @Override
    public void normalX(int index, float normalX) {
        MemoryUtil.memPutByte(this.ptr + index * STRIDE + 28L, DataPacker.packNormI8(normalX));
    }

    @Override
    public void normalY(int index, float normalY) {
        MemoryUtil.memPutByte(this.ptr + index * STRIDE + 29L, DataPacker.packNormI8(normalY));
    }

    @Override
    public void normalZ(int index, float normalZ) {
        MemoryUtil.memPutByte(this.ptr + index * STRIDE + 30L, DataPacker.packNormI8(normalZ));
    }

    public void midU(int index, float midU) {
        MemoryUtil.memPutInt(this.ptr + index * STRIDE + 32L, Float.floatToIntBits(midU));
    }

    public void midV(int index, float midV) {
        MemoryUtil.memPutInt(this.ptr + index * STRIDE + 36L, Float.floatToIntBits(midV));
    }

    public void packedTangent(int index, int tangent) {
        MemoryUtil.memPutInt(this.ptr + index * STRIDE + 40L, tangent);
    }

    public void packedMidBlock(int index, int midBlock) {
        MemoryUtil.memPutInt(this.ptr + index * STRIDE + 44L, midBlock);
    }

    public void mcEntityX(int index, short blockId) {
        MemoryUtil.memPutShort(this.ptr + index * STRIDE + 48L, blockId);
    }

    public void mcEntityY(int index, short renderType) {
        MemoryUtil.memPutShort(this.ptr + index * STRIDE + 50L, renderType);
    }

    private static int repackTangent(int packedTangent) {
        float x = NormI8.unpackX(packedTangent) + 1.0F;
        float y = NormI8.unpackY(packedTangent) + 1.0F;
        float z = NormI8.unpackZ(packedTangent) + 1.0F;
        float w = NormI8.unpackW(packedTangent) + 1.0F;
        return NormI8.pack(x, y, z, w);
    }

    private static int repackMidBlock(int midBlock) {
        float x = (midBlock & 0xFF) * 0.015625F + 2.0F;
        float y = ((midBlock >> 8) & 0xFF) * 0.015625F + 2.0F;
        float z = ((midBlock >> 16) & 0xFF) * 0.015625F + 2.0F;
        int emission = (midBlock >> 24) & 0xFF;
        return ((int) (x * 64.0F) & 0xFF)
            | (((int) (y * 64.0F) & 0xFF) << 8)
            | (((int) (z * 64.0F) & 0xFF) << 16)
            | (emission << 24);
    }
}
