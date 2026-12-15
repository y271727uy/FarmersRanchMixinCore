package com.y271727uy.FRMC.integration.guideme.scene;

/**
 * 由 mixin 实现在 GuideME 的 GuidebookLevel 上：记录当前只显示哪一层。
 * 隐藏层的方块对渲染、点选、面剔除都表现为空气，场景边界与相机不受影响。
 */
public interface SceneLevelLayers {
    /** 显示全部层。 */
    int ALL = Integer.MIN_VALUE;

    int frmc$getVisibleLayer();

    void frmc$setVisibleLayer(int y);
}
