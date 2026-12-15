/*
 * Ported from GuideNH (com.hfstudio.guidenh.guide.document.block.functiongraph.FunctionExpr),
 * Copyright (c) GuideNH contributors, LGPL-3.0. See third_party/GuideNH-NOTICE.txt.
 */
package com.y271727uy.FRMC.capability.guidemeextras.graph;

/**
 * 以 x、y 求值的函数表达式树。定义域或运算失败返回 {@link Double#NaN}，采样时据此断开折线。
 */
public interface FunctionExpr {
    double evaluate(double x, double y);

    record Constant(double value) implements FunctionExpr {
        @Override
        public double evaluate(double x, double y) {
            return value;
        }
    }

    /** which = 0 为 x，1 为 y。 */
    record Variable(int which) implements FunctionExpr {
        @Override
        public double evaluate(double x, double y) {
            return which == 0 ? x : y;
        }
    }

    record Neg(FunctionExpr inner) implements FunctionExpr {
        @Override
        public double evaluate(double x, double y) {
            return -inner.evaluate(x, y);
        }
    }

    /** {@code |expr|}。 */
    record Abs(FunctionExpr inner) implements FunctionExpr {
        @Override
        public double evaluate(double x, double y) {
            return Math.abs(inner.evaluate(x, y));
        }
    }

    /** 后缀阶乘；非整数用 gamma 推广，负整数无定义。 */
    record Factorial(FunctionExpr inner) implements FunctionExpr {
        @Override
        public double evaluate(double x, double y) {
            return FunctionLibrary.factorial(inner.evaluate(x, y));
        }
    }

    enum Op { ADD, SUB, MUL, DIV, MOD, POW }

    record Binary(Op op, FunctionExpr left, FunctionExpr right) implements FunctionExpr {
        @Override
        public double evaluate(double x, double y) {
            double a = left.evaluate(x, y);
            double b = right.evaluate(x, y);
            return switch (op) {
                case ADD -> a + b;
                case SUB -> a - b;
                case MUL -> a * b;
                case DIV -> b == 0d ? Double.NaN : a / b;
                case MOD -> b == 0d ? Double.NaN : a % b;
                case POW -> Math.pow(a, b);
            };
        }
    }

    record Call(String name, FunctionExpr[] args) implements FunctionExpr {
        @Override
        public double evaluate(double x, double y) {
            if (args.length == 1) {
                return FunctionLibrary.call1(name, args[0].evaluate(x, y));
            }
            if (args.length == 2) {
                return FunctionLibrary.call2(name, args[0].evaluate(x, y), args[1].evaluate(x, y));
            }
            return Double.NaN;
        }
    }
}
