package com.y271727uy.FRMC.integration.guideme.graph;

import guideme.color.ColorValue;

import javax.annotation.Nullable;

/**
 * 函数图上手动标记的点：显式坐标 {@code x, y}，或第 plot 条曲线在 {@code atX} / {@code atY} 处的点。
 *
 * @param color null 时沿用所在曲线的颜色
 */
public record GraphPoint(Mode mode, int plotIndex, double a, double b, @Nullable ColorValue color, @Nullable String label) {
    public enum Mode { EXPLICIT, PLOT_AT_X, PLOT_AT_Y }
}
