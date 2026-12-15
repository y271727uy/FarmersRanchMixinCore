/*
 * Ported from GuideNH (com.hfstudio.guidenh.guide.document.block.functiongraph.FunctionExprParser),
 * Copyright (c) GuideNH contributors, LGPL-3.0. See third_party/GuideNH-NOTICE.txt.
 * FRMC change: parse errors are reported to the caller instead of silently becoming NaN.
 */
package com.y271727uy.FRMC.capability.guidemeextras.graph;

/**
 * 函数表达式的递归下降解析器。语法宽松：隐式乘法（{@code 2x}、{@code 3sin(x)}）、
 * {@code √}/{@code ∛} 前缀、{@code |expr|} 绝对值、后缀阶乘、{@code ² ³} 上标、π/τ 常量。
 * <p>
 * 优先级（低到高）：{@code + -} → {@code * / %} → 一元负号 → {@code ^}（右结合）→ 后缀 {@code !} → 基本项。
 */
public final class FunctionExprParser {
    private final String src;
    private final int defaultVar;
    private int pos;

    private FunctionExprParser(String src, int defaultVar) {
        this.src = src;
        this.defaultVar = defaultVar;
    }

    /** 表达式无法解析；message 为英文的定位说明，供指南作者排错。 */
    public static final class ParseError extends Exception {
        public ParseError(String message) {
            super(message);
        }
    }

    /**
     * @param defaultVar 未知单字母标识符映射到的变量：普通 {@code y = f(x)} 传 0，反函数 {@code x = f(y)} 传 1
     */
    public static FunctionExpr parse(String source, int defaultVar) throws ParseError {
        if (source == null || source.isBlank()) {
            throw new ParseError("empty expression");
        }
        FunctionExprParser parser = new FunctionExprParser(stripAssignmentPrefix(source.trim()), defaultVar);
        try {
            FunctionExpr root = parser.parseAdditive();
            parser.skipWhitespace();
            if (parser.pos != parser.src.length()) {
                throw new ParseError("unexpected '" + parser.src.charAt(parser.pos) + "' at " + (parser.pos + 1));
            }
            return root;
        } catch (IllegalStateException e) {
            throw new ParseError(e.getMessage());
        }
    }

    /** 允许作者照写 {@code y = sin(x)}。 */
    private static String stripAssignmentPrefix(String s) {
        int eq = s.indexOf('=');
        if (eq <= 0) {
            return s;
        }
        String head = s.substring(0, eq).trim();
        if (head.equals("y") || head.equals("x") || head.equalsIgnoreCase("f(x)") || head.equalsIgnoreCase("f(y)")) {
            return s.substring(eq + 1).trim();
        }
        return s;
    }

    private FunctionExpr parseAdditive() {
        FunctionExpr left = parseMultiplicative();
        while (true) {
            skipWhitespace();
            if (pos >= src.length()) {
                return left;
            }
            char c = src.charAt(pos);
            if (c == '+') {
                pos++;
                left = new FunctionExpr.Binary(FunctionExpr.Op.ADD, left, parseMultiplicative());
            } else if (c == '-' || c == '−') {
                pos++;
                left = new FunctionExpr.Binary(FunctionExpr.Op.SUB, left, parseMultiplicative());
            } else {
                return left;
            }
        }
    }

    private FunctionExpr parseMultiplicative() {
        FunctionExpr left = parseUnary();
        while (true) {
            skipWhitespace();
            if (pos >= src.length()) {
                return left;
            }
            char c = src.charAt(pos);
            if (c == '*' || c == '×' || c == '⋅' || c == '·') {
                pos++;
                left = new FunctionExpr.Binary(FunctionExpr.Op.MUL, left, parseUnary());
            } else if (c == '/' || c == '÷') {
                pos++;
                left = new FunctionExpr.Binary(FunctionExpr.Op.DIV, left, parseUnary());
            } else if (c == '%') {
                pos++;
                left = new FunctionExpr.Binary(FunctionExpr.Op.MOD, left, parseUnary());
            } else if (isImplicitMultiplyStart(c)) {
                left = new FunctionExpr.Binary(FunctionExpr.Op.MUL, left, parseUnary());
            } else {
                return left;
            }
        }
    }

    /**
     * 紧跟在基本项后的标识符或 '(' 触发隐式乘法。'|' 故意排除：
     * 否则 {@code |x| - 1} 里的收尾 '|' 会被当成新的绝对值开头。
     */
    private static boolean isImplicitMultiplyStart(char c) {
        return c == '(' || Character.isLetter(c) || c == '√' || c == '∛';
    }

    private FunctionExpr parseUnary() {
        skipWhitespace();
        if (pos >= src.length()) {
            throw new IllegalStateException("unexpected end of expression");
        }
        char c = src.charAt(pos);
        if (c == '+') {
            pos++;
            return parseUnary();
        }
        if (c == '-' || c == '−') {
            pos++;
            return new FunctionExpr.Neg(parseUnary());
        }
        if (c == '√') {
            pos++;
            return new FunctionExpr.Call("sqrt", new FunctionExpr[]{parseUnary()});
        }
        if (c == '∛') {
            pos++;
            return new FunctionExpr.Call("cbrt", new FunctionExpr[]{parseUnary()});
        }
        return parsePower();
    }

    private FunctionExpr parsePower() {
        FunctionExpr base = parsePostfix();
        skipWhitespace();
        if (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == '^' || c == '∧') {
                pos++;
                return new FunctionExpr.Binary(FunctionExpr.Op.POW, base, parseUnary());
            }
            if (c == '²') {
                pos++;
                return new FunctionExpr.Binary(FunctionExpr.Op.POW, base, new FunctionExpr.Constant(2d));
            }
            if (c == '³') {
                pos++;
                return new FunctionExpr.Binary(FunctionExpr.Op.POW, base, new FunctionExpr.Constant(3d));
            }
        }
        return base;
    }

    private FunctionExpr parsePostfix() {
        FunctionExpr inner = parsePrimary();
        while (true) {
            skipWhitespace();
            if (pos < src.length() && src.charAt(pos) == '!') {
                pos++;
                inner = new FunctionExpr.Factorial(inner);
            } else {
                return inner;
            }
        }
    }

    private FunctionExpr parsePrimary() {
        skipWhitespace();
        if (pos >= src.length()) {
            throw new IllegalStateException("unexpected end of expression");
        }
        char c = src.charAt(pos);
        if (c == '(') {
            pos++;
            FunctionExpr inner = parseAdditive();
            expect(')');
            return inner;
        }
        if (c == '|') {
            pos++;
            FunctionExpr inner = parseAdditive();
            expect('|');
            return new FunctionExpr.Abs(inner);
        }
        if (Character.isDigit(c) || c == '.') {
            return parseNumber();
        }
        if (Character.isLetter(c) || c == '_') {
            return parseIdentifierOrCall();
        }
        throw new IllegalStateException("unexpected '" + c + "' at " + (pos + 1));
    }

    private void expect(char closing) {
        skipWhitespace();
        if (pos >= src.length() || src.charAt(pos) != closing) {
            throw new IllegalStateException("missing '" + closing + "'");
        }
        pos++;
    }

    private FunctionExpr parseNumber() {
        int start = pos;
        boolean dot = false;
        boolean exp = false;
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (Character.isDigit(c)) {
                pos++;
            } else if (c == '.' && !dot && !exp) {
                dot = true;
                pos++;
            } else if ((c == 'e' || c == 'E') && !exp && pos + 1 < src.length()
                    && (Character.isDigit(src.charAt(pos + 1)) || src.charAt(pos + 1) == '+' || src.charAt(pos + 1) == '-')) {
                // 只有后面跟数字/符号时才当作科学计数法，"2e" 仍是 2·e
                exp = true;
                pos++;
                if (src.charAt(pos) == '+' || src.charAt(pos) == '-') {
                    pos++;
                }
            } else {
                break;
            }
        }
        String text = src.substring(start, pos);
        try {
            return new FunctionExpr.Constant(Double.parseDouble(text));
        } catch (NumberFormatException e) {
            throw new IllegalStateException("bad number '" + text + "'");
        }
    }

    private FunctionExpr parseIdentifierOrCall() {
        char first = src.charAt(pos);
        if (first == 'π' || first == 'τ' || first == 'φ') {
            pos++;
            return new FunctionExpr.Constant(FunctionLibrary.constant(String.valueOf(first)));
        }
        int start = pos;
        while (pos < src.length() && (Character.isLetterOrDigit(src.charAt(pos)) || src.charAt(pos) == '_')) {
            pos++;
        }
        String name = src.substring(start, pos);
        skipWhitespace();
        if (pos < src.length() && src.charAt(pos) == '(') {
            int arity = FunctionLibrary.arity(name);
            if (arity == 0) {
                throw new IllegalStateException("unknown function '" + name + "'");
            }
            pos++;
            FunctionExpr a = parseAdditive();
            skipWhitespace();
            FunctionExpr b = null;
            if (pos < src.length() && src.charAt(pos) == ',') {
                pos++;
                b = parseAdditive();
            }
            expect(')');
            int given = b == null ? 1 : 2;
            if (given != arity) {
                throw new IllegalStateException("'" + name + "' takes " + arity + " argument(s)");
            }
            return new FunctionExpr.Call(name, b == null ? new FunctionExpr[]{a} : new FunctionExpr[]{a, b});
        }
        if (name.equals("x")) {
            return new FunctionExpr.Variable(0);
        }
        if (name.equals("y")) {
            return new FunctionExpr.Variable(1);
        }
        double constant = FunctionLibrary.constant(name);
        if (!Double.isNaN(constant)) {
            return new FunctionExpr.Constant(constant);
        }
        // 未知单字母（如 t）视为自变量
        if (name.length() == 1) {
            return new FunctionExpr.Variable(defaultVar);
        }
        throw new IllegalStateException("unknown name '" + name + "'");
    }

    private void skipWhitespace() {
        while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
            pos++;
        }
    }
}
