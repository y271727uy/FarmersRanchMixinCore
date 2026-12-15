/*
 * Tag and attribute handling adapted from GuideNH
 * (com.hfstudio.guidenh.guide.compiler.tags.functiongraph.FunctionGraphTagCompiler, FunctionTagCompiler,
 * FunctionGraphAttrs), Copyright (c) GuideNH contributors, LGPL-3.0. See third_party/GuideNH-NOTICE.txt.
 */
package com.y271727uy.FRMC.integration.guideme.graph;

import com.y271727uy.FRMC.capability.guidemeextras.graph.Curve;
import com.y271727uy.FRMC.capability.guidemeextras.graph.DomainPredicate;
import com.y271727uy.FRMC.capability.guidemeextras.graph.FunctionExpr;
import com.y271727uy.FRMC.capability.guidemeextras.graph.FunctionExprParser;
import com.y271727uy.FRMC.capability.guidemeextras.graph.GraphMath;
import guideme.color.ColorValue;
import guideme.color.ConstantColor;
import guideme.compiler.PageCompiler;
import guideme.compiler.tags.BlockTagCompiler;
import guideme.compiler.tags.MdxAttrs;
import guideme.document.LytErrorSink;
import guideme.document.block.LytBlockContainer;
import guideme.libs.mdast.model.MdAstAnyContent;
import guideme.libs.mdast.model.MdAstParagraph;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import net.minecraft.client.resources.language.I18n;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * {@code <FunctionGraph>} 容器（子元素 {@code <Plot>} / {@code <Function>} / {@code <Point>}），
 * 以及单曲线简写 {@code <Function expr="..."/>}。
 */
public final class FunctionGraphTagCompiler extends BlockTagCompiler {
    /** 曲线默认配色，按出现顺序循环使用。 */
    private static final ColorValue[] PALETTE = {
            new ConstantColor(0xFFE15759), new ConstantColor(0xFF4E79A7), new ConstantColor(0xFF59A14F),
            new ConstantColor(0xFFF28E2B), new ConstantColor(0xFF76B7B2), new ConstantColor(0xFFB07AA1),
            new ConstantColor(0xFFEDC948), new ConstantColor(0xFF9C755F), new ConstantColor(0xFFFF9DA7),
            new ConstantColor(0xFF1F77B4), new ConstantColor(0xFFFF7F0E), new ConstantColor(0xFF2CA02C),
            new ConstantColor(0xFFD62728), new ConstantColor(0xFF9467BD),
    };

    @Override
    public Set<String> getTagNames() {
        return Set.of("FunctionGraph", "Function");
    }

    @Override
    protected void compile(PageCompiler compiler, LytBlockContainer parent, MdxJsxElementFields el) {
        LytFunctionGraph graph = new LytFunctionGraph();
        applyContainerAttributes(compiler, parent, el, graph);

        if ("Function".equals(el.name())) {
            GraphPlot plot = parsePlot(compiler, parent, el, 0);
            if (plot != null) {
                graph.addPlot(plot);
                parent.append(graph);
            }
            return;
        }

        for (MdxJsxElementFields child : childElements(el)) {
            String name = child.name();
            if ("Plot".equals(name) || "Function".equals(name)) {
                GraphPlot plot = parsePlot(compiler, parent, child, graph.plotCount());
                if (plot != null) {
                    graph.addPlot(plot);
                }
            } else if ("Point".equals(name)) {
                GraphPoint point = parsePoint(compiler, parent, child);
                if (point != null) {
                    graph.addPoint(point);
                }
            } else {
                parent.appendError(compiler, I18n.get("frmc.guideme.graph.unknown_child", name), child);
            }
        }
        parent.append(graph);
    }

    /** 子元素可能直接是 JSX 节点，也可能因写在同一行而被包进段落。 */
    private static List<MdxJsxElementFields> childElements(MdxJsxElementFields el) {
        List<MdxJsxElementFields> result = new ArrayList<>();
        for (MdAstAnyContent child : el.children()) {
            if (child instanceof MdxJsxElementFields jsx) {
                result.add(jsx);
            } else if (child instanceof MdAstParagraph paragraph) {
                for (Object inner : paragraph.children()) {
                    if (inner instanceof MdxJsxElementFields jsx) {
                        result.add(jsx);
                    }
                }
            }
        }
        return result;
    }

    private static void applyContainerAttributes(PageCompiler compiler, LytErrorSink errors, MdxJsxElementFields el,
                                                 LytFunctionGraph graph) {
        graph.setTitle(MdxAttrs.getString(compiler, errors, el, "title", null));
        graph.setXLabel(MdxAttrs.getString(compiler, errors, el, "xLabel", null));
        graph.setYLabel(MdxAttrs.getString(compiler, errors, el, "yLabel", null));
        graph.setExplicitSize(MdxAttrs.getInt(compiler, errors, el, "width", -1),
                MdxAttrs.getInt(compiler, errors, el, "height", -1));
        graph.setColors(
                MdxAttrs.getColor(compiler, errors, el, "background", LytFunctionGraph.BACKGROUND),
                MdxAttrs.getColor(compiler, errors, el, "border", LytFunctionGraph.BORDER),
                MdxAttrs.getColor(compiler, errors, el, "axisColor", LytFunctionGraph.AXIS),
                MdxAttrs.getColor(compiler, errors, el, "gridColor", LytFunctionGraph.GRID));
        graph.setShowGrid(MdxAttrs.getBoolean(compiler, errors, el, "showGrid", true));
        graph.setShowAxes(MdxAttrs.getBoolean(compiler, errors, el, "showAxes", true));

        String xRange = el.getAttributeString("xRange", null);
        if (xRange == null && !"Function".equals(el.name())) {
            // 容器上 domain 是 xRange 的旧写法；<Function> 上的 domain 属于曲线本身
            xRange = el.getAttributeString("domain", null);
        }
        double[] xr = xRange != null ? GraphMath.parseRange(xRange)
                : new double[]{number(el, "xMin"), number(el, "xMax")};
        graph.setXRange(xr[0], xr[1]);
        String yRange = el.getAttributeString("yRange", null);
        double[] yr = yRange != null ? GraphMath.parseRange(yRange)
                : new double[]{number(el, "yMin"), number(el, "yMax")};
        graph.setYRange(yr[0], yr[1]);
        graph.setSteps(number(el, "xStep"), number(el, "yStep"));
        graph.setQuadrantMask(GraphMath.parseQuadrantMask(el.getAttributeString("quadrants", null)));
    }

    @Nullable
    private static GraphPlot parsePlot(PageCompiler compiler, LytErrorSink errors, MdxJsxElementFields el, int index) {
        String expr = MdxAttrs.getString(compiler, errors, el, "expr", null);
        if (expr == null || expr.isBlank()) {
            errors.appendError(compiler, I18n.get("frmc.guideme.graph.missing_expr", el.name()), el);
            return null;
        }
        boolean inverse = MdxAttrs.getBoolean(compiler, errors, el, "inverse", false);
        FunctionExpr ast;
        try {
            ast = FunctionExprParser.parse(expr, inverse ? 1 : 0);
        } catch (FunctionExprParser.ParseError e) {
            errors.appendError(compiler, I18n.get("frmc.guideme.graph.bad_expr", expr, e.getMessage()), el);
            return null;
        }
        Curve curve = new Curve(expr, ast, inverse,
                DomainPredicate.parse(MdxAttrs.getString(compiler, errors, el, "domain", null)));
        ColorValue color = MdxAttrs.getColor(compiler, errors, el, "color", PALETTE[Math.floorMod(index, PALETTE.length)]);
        ColorValue pointColor = el.hasAttribute("autoPointColor")
                ? MdxAttrs.getColor(compiler, errors, el, "autoPointColor", color) : null;
        return new GraphPlot(curve, color,
                MdxAttrs.getString(compiler, errors, el, "label", null),
                MdxAttrs.getString(compiler, errors, el, "tooltip", null),
                MdxAttrs.getBoolean(compiler, errors, el, "showFunction", true),
                MdxAttrs.getBoolean(compiler, errors, el, "showValues", true),
                number(el, "pointEveryX"),
                number(el, "pointEveryY"),
                GraphPlot.PointLabel.parse(el.getAttributeString("autoPointLabel", null)),
                pointColor);
    }

    @Nullable
    private static GraphPoint parsePoint(PageCompiler compiler, LytErrorSink errors, MdxJsxElementFields el) {
        ColorValue color = el.hasAttribute("color") ? MdxAttrs.getColor(compiler, errors, el, "color", null) : null;
        String label = MdxAttrs.getString(compiler, errors, el, "label", null);
        double x = number(el, "x");
        double y = number(el, "y");
        if (!Double.isNaN(x) && !Double.isNaN(y)) {
            return new GraphPoint(GraphPoint.Mode.EXPLICIT, -1, x, y, color, label);
        }
        int plot = MdxAttrs.getInt(compiler, errors, el, "plot", -1);
        if (plot >= 0) {
            double atX = number(el, "atX");
            if (!Double.isNaN(atX)) {
                return new GraphPoint(GraphPoint.Mode.PLOT_AT_X, plot, atX, 0d, color, label);
            }
            double atY = number(el, "atY");
            if (!Double.isNaN(atY)) {
                return new GraphPoint(GraphPoint.Mode.PLOT_AT_Y, plot, atY, 0d, color, label);
            }
        }
        errors.appendError(compiler, I18n.get("frmc.guideme.graph.bad_point"), el);
        return null;
    }

    /** 数字属性，支持 pi / e 等常量；缺省为 NaN。 */
    private static double number(MdxJsxElementFields el, String name) {
        return GraphMath.parseDouble(el.getAttributeString(name, null), Double.NaN);
    }
}
