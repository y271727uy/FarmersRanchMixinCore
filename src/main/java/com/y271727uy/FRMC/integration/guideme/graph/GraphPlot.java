package com.y271727uy.FRMC.integration.guideme.graph;

import com.y271727uy.FRMC.capability.guidemeextras.graph.Curve;
import guideme.color.ColorValue;

import javax.annotation.Nullable;

/**
 * 函数图里的一条曲线及其样式。
 *
 * @param pointEveryX    每隔多少 x 自动标一个点，NaN 表示不标
 * @param pointEveryY    曲线与每隔多少 y 的水平线的交点处标点，NaN 表示不标
 * @param pointColor     自动标点颜色，null 时沿用曲线色
 */
public record GraphPlot(Curve curve, ColorValue color, @Nullable String label, @Nullable String tooltip,
                        boolean showFunction, boolean showValues,
                        double pointEveryX, double pointEveryY, PointLabel pointLabel, @Nullable ColorValue pointColor) {

    public boolean hasAutoPoints() {
        return pointEveryX > 0d || pointEveryY > 0d;
    }

    public ColorValue effectivePointColor() {
        return pointColor != null ? pointColor : color;
    }

    /** 自动标点旁显示的坐标文字。 */
    public enum PointLabel {
        NONE, X, Y, XY;

        public static PointLabel parse(@Nullable String value) {
            if (value == null) {
                return NONE;
            }
            return switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
                case "x" -> X;
                case "y" -> Y;
                case "xy", "both", "true", "on" -> XY;
                default -> NONE;
            };
        }
    }
}
