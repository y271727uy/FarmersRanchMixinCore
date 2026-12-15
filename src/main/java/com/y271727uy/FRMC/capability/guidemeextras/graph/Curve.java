package com.y271727uy.FRMC.capability.guidemeextras.graph;

/**
 * 一条可求值的曲线。普通曲线 {@code y = f(x)}，inverse 时为 {@code x = f(y)}。
 */
public record Curve(String source, FunctionExpr expression, boolean inverse, DomainPredicate domain) {
    public Curve {
        domain = domain == null ? DomainPredicate.ALWAYS : domain;
    }

    /** 自变量处的因变量值；不在定义域内或无定义时为 NaN。 */
    public double evaluate(double independent) {
        if (inverse) {
            return domain.accepts(0d, independent) ? expression.evaluate(0d, independent) : Double.NaN;
        }
        return domain.accepts(independent, 0d) ? expression.evaluate(independent, 0d) : Double.NaN;
    }

    /** 悬停提示里的函数式，如 {@code y = sin(x)}。 */
    public String display() {
        String trimmed = source.trim();
        if (trimmed.startsWith("x =") || trimmed.startsWith("y =") || trimmed.startsWith("x=") || trimmed.startsWith("y=")) {
            return trimmed;
        }
        return (inverse ? "x = " : "y = ") + trimmed;
    }
}
