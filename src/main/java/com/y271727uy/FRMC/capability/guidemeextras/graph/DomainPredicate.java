/*
 * Ported from GuideNH (com.hfstudio.guidenh.guide.document.block.functiongraph.DomainPredicate),
 * Copyright (c) GuideNH contributors, LGPL-3.0. See third_party/GuideNH-NOTICE.txt.
 */
package com.y271727uy.FRMC.capability.guidemeextras.graph;

/**
 * 限定曲线采样范围的谓词；返回 false 的位置与 NaN 一样会断开折线。
 * 语法：{@code "a..b"}（x 区间）或逗号分隔的比较子句 {@code "x>=0, x<5"}。
 */
@FunctionalInterface
public interface DomainPredicate {
    DomainPredicate ALWAYS = (x, y) -> true;

    boolean accepts(double x, double y);

    default DomainPredicate and(DomainPredicate other) {
        if (other == null || other == ALWAYS) {
            return this;
        }
        if (this == ALWAYS) {
            return other;
        }
        DomainPredicate self = this;
        return (x, y) -> self.accepts(x, y) && other.accepts(x, y);
    }

    /** 无法识别的子句被忽略。 */
    static DomainPredicate parse(String spec) {
        if (spec == null || spec.isBlank()) {
            return ALWAYS;
        }
        DomainPredicate result = ALWAYS;
        for (String clause : spec.split(",")) {
            DomainPredicate parsed = parseClause(clause.trim());
            if (parsed != null) {
                result = result.and(parsed);
            }
        }
        return result;
    }

    private static DomainPredicate parseClause(String clause) {
        if (clause.isEmpty()) {
            return null;
        }
        int dotDot = clause.indexOf("..");
        if (dotDot >= 0) {
            double min = parseNumberOrConstant(clause.substring(0, dotDot).trim(), Double.NEGATIVE_INFINITY);
            double max = parseNumberOrConstant(clause.substring(dotDot + 2).trim(), Double.POSITIVE_INFINITY);
            return (x, y) -> x >= min && x <= max;
        }
        for (String op : new String[]{"<=", ">=", "==", "<", ">", "="}) {
            int idx = clause.indexOf(op);
            if (idx <= 0) {
                continue;
            }
            String left = clause.substring(0, idx).trim();
            String right = clause.substring(idx + op.length()).trim();
            if (left.equals("x") || left.equals("y")) {
                double v = parseNumberOrConstant(right, Double.NaN);
                return Double.isNaN(v) ? null : comparison(left.equals("x") ? 0 : 1, op, v, false);
            }
            if (right.equals("x") || right.equals("y")) {
                double v = parseNumberOrConstant(left, Double.NaN);
                return Double.isNaN(v) ? null : comparison(right.equals("x") ? 0 : 1, op, v, true);
            }
        }
        return null;
    }

    /** reversed：字面量写在左边。 */
    private static DomainPredicate comparison(int which, String op, double v, boolean reversed) {
        return (x, y) -> {
            double lhs = which == 0 ? x : y;
            double a = reversed ? v : lhs;
            double b = reversed ? lhs : v;
            return switch (op) {
                case "<" -> a < b;
                case "<=" -> a <= b;
                case ">" -> a > b;
                case ">=" -> a >= b;
                default -> Math.abs(a - b) < 1e-9;
            };
        };
    }

    /** 数字或 pi / e / tau / phi。 */
    static double parseNumberOrConstant(String text, double fallback) {
        if (text == null || text.isEmpty()) {
            return fallback;
        }
        double constant = FunctionLibrary.constant(text);
        if (!Double.isNaN(constant)) {
            return constant;
        }
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
