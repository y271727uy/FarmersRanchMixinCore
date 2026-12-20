package com.y271727uy.FRMC.mixin.oculus.perf.shadowcull;

import com.y271727uy.FRMC.integration.oculus.perf.ShadowRegionMaskAccess;
import com.y271727uy.FRMC.integration.oculus.perf.ShadowRegionMaskVersion;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderRegion.class, priority = 1100, remap = false)
public abstract class RenderRegionNonEmptyMaskMixin implements ShadowRegionMaskAccess {
    @Unique
    private long frmc$nonEmptyMask0;
    @Unique
    private long frmc$nonEmptyMask1;
    @Unique
    private long frmc$nonEmptyMask2;
    @Unique
    private long frmc$nonEmptyMask3;

    @Override
    public void frmc$setNonEmptyBit(int sectionIndex, boolean nonEmpty) {
        long bit = 1L << (sectionIndex & 63);
        switch (sectionIndex >>> 6) {
            case 0 -> {
                long prev = this.frmc$nonEmptyMask0;
                long next = nonEmpty ? (prev | bit) : (prev & ~bit);
                if (next != prev) {
                    this.frmc$nonEmptyMask0 = next;
                    ShadowRegionMaskVersion.bump();
                }
            }
            case 1 -> {
                long prev = this.frmc$nonEmptyMask1;
                long next = nonEmpty ? (prev | bit) : (prev & ~bit);
                if (next != prev) {
                    this.frmc$nonEmptyMask1 = next;
                    ShadowRegionMaskVersion.bump();
                }
            }
            case 2 -> {
                long prev = this.frmc$nonEmptyMask2;
                long next = nonEmpty ? (prev | bit) : (prev & ~bit);
                if (next != prev) {
                    this.frmc$nonEmptyMask2 = next;
                    ShadowRegionMaskVersion.bump();
                }
            }
            case 3 -> {
                long prev = this.frmc$nonEmptyMask3;
                long next = nonEmpty ? (prev | bit) : (prev & ~bit);
                if (next != prev) {
                    this.frmc$nonEmptyMask3 = next;
                    ShadowRegionMaskVersion.bump();
                }
            }
            default -> {
            }
        }
    }

    @Override
    public long frmc$getNonEmptyMask0() {
        return this.frmc$nonEmptyMask0;
    }

    @Override
    public long frmc$getNonEmptyMask1() {
        return this.frmc$nonEmptyMask1;
    }

    @Override
    public long frmc$getNonEmptyMask2() {
        return this.frmc$nonEmptyMask2;
    }

    @Override
    public long frmc$getNonEmptyMask3() {
        return this.frmc$nonEmptyMask3;
    }

    @Override
    public boolean frmc$hasAnyNonEmptySection() {
        return (this.frmc$nonEmptyMask0
            | this.frmc$nonEmptyMask1
            | this.frmc$nonEmptyMask2
            | this.frmc$nonEmptyMask3) != 0L;
    }

    @Inject(method = "addSection(Lme/jellysquid/mods/sodium/client/render/chunk/RenderSection;)V", at = @At("TAIL"), require = 0)
    private void frmc$onAddSectionMask(RenderSection section, CallbackInfo ci) {
        this.frmc$setNonEmptyBit(section.getSectionIndex(), section.getFlags() != 0);
        ShadowRegionMaskVersion.bump();
    }

    @Inject(method = "removeSection(Lme/jellysquid/mods/sodium/client/render/chunk/RenderSection;)V", at = @At("TAIL"), require = 0)
    private void frmc$onRemoveSectionMask(RenderSection section, CallbackInfo ci) {
        this.frmc$setNonEmptyBit(section.getSectionIndex(), false);
        ShadowRegionMaskVersion.bump();
    }
}
