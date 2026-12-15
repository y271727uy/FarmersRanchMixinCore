package com.y271727uy.FRMC.integration.guideme.scene;

/**
 * 由 mixin 实现在 GuideME 的 LytGuidebookScene 上。
 */
public interface SceneExtrasHost {
    SceneExtrasState frmc$extras();

    /** 重新生成场景右侧工具栏（GuideME 私有方法 updateToolbar）。 */
    void frmc$refreshToolbar();
}
