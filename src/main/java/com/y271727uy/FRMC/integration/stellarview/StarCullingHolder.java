package com.y271727uy.FRMC.integration.stellarview;

/** 由 mixin 加到 Stellar View 的 {@code CelestialInstancedBuffer} 上，保存该缓冲的星星分块表。 */
public interface StarCullingHolder {
    StarCulling.Table frmc$getStarCulling();

    void frmc$setStarCulling(StarCulling.Table table);
}
