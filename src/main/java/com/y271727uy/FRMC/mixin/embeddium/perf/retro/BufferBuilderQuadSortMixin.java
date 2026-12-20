package com.y271727uy.FRMC.mixin.embeddium.perf.retro;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.y271727uy.FRMC.integration.embeddium.perf.QuadSortFastPath;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.ByteBuffer;

@Mixin(value = BufferBuilder.class, priority = 1500)
public abstract class BufferBuilderQuadSortMixin {
    @Shadow
    private ByteBuffer buffer;

    @Shadow
    private int renderedBufferPointer;

    @Shadow
    private int nextElementByte;

    @Shadow
    private int vertices;

    @Shadow
    private VertexFormat format;

    @Shadow
    private VertexFormat.Mode mode;

    @Shadow
    private Vector3f[] sortingPoints;

    @Shadow
    private VertexSorting sorting;

    @Unique
    private float[] frmc$flatCenters;

    @Unique
    private int frmc$flatQuadCount;

    @Inject(
        method = "setQuadSorting(Lcom/mojang/blaze3d/vertex/VertexSorting;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void frmc$setQuadSortingFlat(VertexSorting sorting, CallbackInfo ci) {
        if (!EmbeddiumPortConfig.flatQuadSorting()) {
            return;
        }
        if (this.mode != VertexFormat.Mode.QUADS) {
            ci.cancel();
            return;
        }
        if (this.buffer == null || this.format == null) {
            return;
        }
        this.sorting = sorting;
        if (this.sortingPoints == null) {
            int quadCount = this.vertices >> 2;
            this.frmc$flatCenters = QuadSortFastPath.extractFlatCenters(
                this.buffer,
                this.renderedBufferPointer,
                this.format.getVertexSize(),
                quadCount,
                this.frmc$flatCenters
            );
            this.frmc$flatQuadCount = quadCount;
            this.sortingPoints = QuadSortFastPath.FLAT_SENTINEL;
        }
        ci.cancel();
    }

    @Inject(
        method = "putSortedQuadIndices(Lcom/mojang/blaze3d/vertex/VertexFormat$IndexType;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void frmc$putSortedQuadIndicesFlat(VertexFormat.IndexType indexType, CallbackInfo ci) {
        if (this.sortingPoints != QuadSortFastPath.FLAT_SENTINEL) {
            return;
        }
        if (this.sorting == null) {
            throw new IllegalStateException("Sorting state uninitialized");
        }
        QuadSortFastPath.sortAndWriteIndices(
            this.buffer,
            this.nextElementByte,
            indexType,
            this.sorting,
            this.frmc$flatCenters,
            this.frmc$flatQuadCount
        );
        ci.cancel();
    }

    @Inject(
        method = "getSortState()Lcom/mojang/blaze3d/vertex/BufferBuilder$SortState;",
        at = @At("HEAD"),
        require = 0
    )
    private void frmc$materializeSortPointsForSortState(CallbackInfoReturnable<BufferBuilder.SortState> cir) {
        if (this.sortingPoints == QuadSortFastPath.FLAT_SENTINEL) {
            this.sortingPoints = QuadSortFastPath.materializeVector3f(
                this.frmc$flatCenters,
                this.frmc$flatQuadCount
            );
            this.frmc$flatQuadCount = 0;
        }
    }

    @Inject(
        method = "restoreSortState(Lcom/mojang/blaze3d/vertex/BufferBuilder$SortState;)V",
        at = @At("HEAD"),
        require = 0
    )
    private void frmc$clearFlatCountOnRestore(BufferBuilder.SortState state, CallbackInfo ci) {
        this.frmc$flatQuadCount = 0;
    }

    @Inject(method = "reset()V", at = @At("TAIL"), require = 0)
    private void frmc$clearFlatCountOnReset(CallbackInfo ci) {
        this.frmc$flatQuadCount = 0;
        if (this.frmc$flatCenters != null && this.frmc$flatCenters.length > QuadSortFastPath.MAX_RETAINED_QUADS * 3) {
            this.frmc$flatCenters = null;
        }
    }
}
