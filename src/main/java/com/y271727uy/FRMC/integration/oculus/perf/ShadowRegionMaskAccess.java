package com.y271727uy.FRMC.integration.oculus.perf;

public interface ShadowRegionMaskAccess {
    void frmc$setNonEmptyBit(int sectionIndex, boolean nonEmpty);

    long frmc$getNonEmptyMask0();

    long frmc$getNonEmptyMask1();

    long frmc$getNonEmptyMask2();

    long frmc$getNonEmptyMask3();

    boolean frmc$hasAnyNonEmptySection();
}
