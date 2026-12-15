/*
 * Range, tick, solver and hit-test helpers ported from GuideNH
 * (com.hfstudio.guidenh.guide.document.block.functiongraph.LytFunctionGraph),
 * Copyright (c) GuideNH contributors, LGPL-3.0. See third_party/GuideNH-NOTICE.txt.
 */
package com.y271727uy.FRMC.capability.guidemeextras.graph;

import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleUnaryOperator;

/** 函数图的纯数值工具，与渲染无关。 */
public final class GraphMath {
    private static final int SOLVE_SCAN_STEPS = 128;
    private static final int SOLVE_BISECT_STEPS = 32;

    private GraphMath() {
    }

    /** 让刻度落在 1/2/5×10ⁿ 一类的“好看”间距上，约 5~10 格。 */
    public static double niceStep(double range) {
        if (!(range > 0d) || !Double.isFinite(range)) {
            return 1d;
        }
        double pow10 = Math.pow(10d, Math.floor(Math.log10(range)));
        double mantissa = range / pow10;
        double base;
        if (mantissa < 1.5d) {
            base = 0.2d;
        } else if (mantissa < 3d) {
            base = 0.5d;
        } else if (mantissa < 7d) {
            base = 1d;
        } else {
            base = 2d;
        }
        return base * pow10;
    }

    public static String formatTick(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-6) {
            return Long.toString((long) Math.rint(value));
        }
        return trimZeros(String.format(Locale.ROOT, "%.2f", value));
    }

    public static String formatValue(double value) {
        if (!Double.isFinite(value)) {
            return Double.toString(value);
        }
        if (Math.abs(value - Math.rint(value)) < 1e-6) {
            return Long.toString((long) Math.rint(value));
        }
        return trimZeros(String.format(Locale.ROOT, "%.3f", value));
    }

    private static String trimZeros(String s) {
        if (s.indexOf('.') < 0) {
            return s;
        }
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '0') {
            end--;
        }
        if (end > 0 && s.charAt(end - 1) == '.') {
            end--;
        }
        return s.substring(0, end);
    }

    /**
     * 在 [min, max] 上扫描 {@code f(t) - target} 的变号区间并二分求根，
     * 每找到一个根回调一次 {@code sink}；返回找到的根数。
     *
     * @param limit 最多回调次数
     */
    public static int findRoots(DoubleUnaryOperator f, double target, double min, double max,
                                int limit, DoubleConsumer sink) {
        int found = 0;
        double prevT = min;
        double prevF = f.applyAsDouble(prevT) - target;
        for (int i = 1; i <= SOLVE_SCAN_STEPS && found < limit; i++) {
            double t = min + (max - min) * i / SOLVE_SCAN_STEPS;
            double value = f.applyAsDouble(t) - target;
            if (Double.isFinite(prevF) && Double.isFinite(value) && prevF * value <= 0d) {
                // 相邻两步都正好为 0 时只记一次
                if (!(prevF == 0d && i > 1)) {
                    sink.accept(bisect(f, target, prevT, t, prevF));
                    found++;
                }
            }
            prevT = t;
            prevF = value;
        }
        return found;
    }

    private static double bisect(DoubleUnaryOperator f, double target, double lo, double hi, double fLo) {
        for (int i = 0; i < SOLVE_BISECT_STEPS; i++) {
            double mid = (lo + hi) * 0.5d;
            double fMid = f.applyAsDouble(mid) - target;
            if (!Double.isFinite(fMid) || Math.abs(fMid) < 1e-12) {
                return mid;
            }
            if (fLo * fMid <= 0d) {
                hi = mid;
            } else {
                lo = mid;
                fLo = fMid;
            }
        }
        return (lo + hi) * 0.5d;
    }

    /** 点到线段最近距离的平方，结果写入 out = {distSq, nearestX, nearestY}。 */
    public static void nearestOnSegment(float px, float py, float x1, float y1, float x2, float y2, float[] out) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float lenSq = dx * dx + dy * dy;
        float t = lenSq < 1e-6f ? 0f : Math.max(0f, Math.min(1f, ((px - x1) * dx + (py - y1) * dy) / lenSq));
        float qx = x1 + t * dx;
        float qy = y1 + t * dy;
        float ex = px - qx;
        float ey = py - qy;
        out[0] = ex * ex + ey * ey;
        out[1] = qx;
        out[2] = qy;
    }

    /**
     * {@code "a..b"} → {a, b}；缺省端为 NaN。
     */
    public static double[] parseRange(String spec) {
        double[] out = {Double.NaN, Double.NaN};
        if (spec == null) {
            return out;
        }
        int sep = spec.indexOf("..");
        if (sep < 0) {
            return out;
        }
        out[0] = parseDouble(spec.substring(0, sep), Double.NaN);
        out[1] = parseDouble(spec.substring(sep + 2), Double.NaN);
        return out;
    }

    public static double parseDouble(String text, double fallback) {
        if (text == null || text.isBlank()) {
            return fallback;
        }
        double parsed = DomainPredicate.parseNumberOrConstant(text.trim(), fallback);
        return Double.isFinite(parsed) ? parsed : fallback;
    }

    /** {@code "1,2"} / {@code "all"} → 象限位掩码（bit i = 第 i+1 象限），0 表示自动。 */
    public static int parseQuadrantMask(String spec) {
        if (spec == null || spec.isBlank()) {
            return 0;
        }
        if (spec.trim().equalsIgnoreCase("all")) {
            return 0xF;
        }
        int mask = 0;
        for (String part : spec.split(",")) {
            try {
                int q = Integer.parseInt(part.trim());
                if (q >= 1 && q <= 4) {
                    mask |= 1 << (q - 1);
                }
            } catch (NumberFormatException ignored) {
                // 忽略无法识别的象限
            }
        }
        return mask;
    }
}
