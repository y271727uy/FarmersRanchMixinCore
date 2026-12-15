/*
 * Layout, sampling, auto-point and hover logic adapted from GuideNH
 * (com.hfstudio.guidenh.guide.document.block.functiongraph.LytFunctionGraph),
 * Copyright (c) GuideNH contributors, LGPL-3.0. See third_party/GuideNH-NOTICE.txt.
 * FRMC changes: rendering rewritten for Minecraft 1.20.1 with anti-aliased float geometry,
 * light/dark theme colors, hover driven by mouse movement instead of drag latching.
 */
package com.y271727uy.FRMC.integration.guideme.graph;

import com.y271727uy.FRMC.capability.guidemeextras.graph.Curve;
import com.y271727uy.FRMC.capability.guidemeextras.graph.GraphMath;
import com.y271727uy.FRMC.capability.guidemeextras.render.ShapeBatch;
import guideme.color.ColorValue;
import guideme.color.ConstantColor;
import guideme.color.SymbolicColor;
import guideme.document.LytRect;
import guideme.document.block.LytBlock;
import guideme.document.interaction.GuideTooltip;
import guideme.document.interaction.InteractiveElement;
import guideme.document.interaction.TextTooltip;
import guideme.layout.LayoutContext;
import guideme.render.RenderContext;
import guideme.ui.GuideUiHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 类似 Desmos 的函数图：多条曲线、网格与坐标轴、手动/自动标点、图例。
 * 鼠标靠近曲线时该曲线加粗，并在光标的 x 处显示一个点和实时坐标。
 */
public final class LytFunctionGraph extends LytBlock implements InteractiveElement {
    // GuideME 1.20.1 的书页始终是深色（BODY_TEXT 亮暗模式都是浅灰），亮色模式也用深色配色，否则会出现白底图
    public static final ConstantColor BACKGROUND = new ConstantColor(0xFF1B1D22);
    public static final ConstantColor BORDER = new ConstantColor(0xFF353943);
    public static final ConstantColor GRID = new ConstantColor(0xFF2A2E36);
    public static final ConstantColor AXIS = new ConstantColor(0xFF7D8491);
    private static final ConstantColor LABEL = new ConstantColor(0xFFB4BBC6);
    private static final ColorValue TITLE = SymbolicColor.BODY_TEXT;

    private static final int DEFAULT_WIDTH = 320;
    private static final int DEFAULT_HEIGHT = 220;
    private static final int PADDING = 8;
    private static final int GAP = 4;
    private static final int AXIS_PAD_LEFT = 28;
    private static final int AXIS_PAD_BOTTOM = 14;
    private static final int MIN_PLOT_HEIGHT = 60;
    private static final int MIN_SAMPLES = 64;
    private static final int MAX_SAMPLES = 1024;
    private static final float LINE_WIDTH = 1.25f;
    private static final float HIGHLIGHT_BONUS = 1f;
    private static final float HIT_THRESHOLD = 4f;
    private static final float POINT_HIT_RADIUS = 6f;
    private static final float POINT_RADIUS = 3f;
    private static final int AUTO_POINT_MAX_PER_PLOT = 96;
    private static final int AUTO_POINT_MAX_TARGETS = 256;
    private static final int LEGEND_SWATCH = 7;
    private static final int LEGEND_ITEM_GAP = 10;
    private static final int LEGEND_ROW_GAP = 2;

    private final List<GraphPlot> plots = new ArrayList<>();
    private final List<GraphPoint> points = new ArrayList<>();

    @Nullable
    private GraphText title;
    @Nullable
    private GraphText xLabel;
    @Nullable
    private GraphText yLabel;
    private int explicitWidth = -1;
    private int explicitHeight = -1;
    private ColorValue background = BACKGROUND;
    private ColorValue border = BORDER;
    private ColorValue axisColor = AXIS;
    private ColorValue gridColor = GRID;
    private boolean showGrid = true;
    private boolean showAxes = true;
    private double explicitXMin = Double.NaN;
    private double explicitXMax = Double.NaN;
    private double explicitYMin = Double.NaN;
    private double explicitYMax = Double.NaN;
    private double explicitXStep = Double.NaN;
    private double explicitYStep = Double.NaN;
    private int quadrantMask;

    private double xMin;
    private double xMax;
    private double yMin;
    private double yMax;
    private double xStep;
    private double yStep;

    private LytRect plotRect = LytRect.empty();
    private float[][] sampleXs;
    private float[][] sampleYs;
    private long sampleKey = Long.MIN_VALUE;
    /** 本帧绘制出的自动标点：{screenX, screenY, dataX, dataY, plotIndex}。 */
    private final List<double[]> autoPointHits = new ArrayList<>();

    private int activePlot = -1;
    private double activeIndependent;
    private int activePoint = -1;
    private double[] activeAutoPoint;
    private final float[] nearest = new float[3];

    // ---- 编译期配置 ----

    public void addPlot(GraphPlot plot) {
        plots.add(plot);
    }

    public void addPoint(GraphPoint point) {
        points.add(point);
    }

    public int plotCount() {
        return plots.size();
    }

    public void setTitle(@Nullable String text) {
        title = text == null || text.isBlank() ? null : new GraphText(text);
    }

    public void setXLabel(@Nullable String text) {
        xLabel = text == null || text.isBlank() ? null : new GraphText(text);
    }

    public void setYLabel(@Nullable String text) {
        yLabel = text == null || text.isBlank() ? null : new GraphText(text);
    }

    public void setExplicitSize(int width, int height) {
        explicitWidth = width > 0 ? width : -1;
        explicitHeight = height > 0 ? height : -1;
    }

    public void setColors(ColorValue background, ColorValue border, ColorValue axis, ColorValue grid) {
        this.background = background;
        this.border = border;
        this.axisColor = axis;
        this.gridColor = grid;
    }

    public void setShowGrid(boolean showGrid) {
        this.showGrid = showGrid;
    }

    public void setShowAxes(boolean showAxes) {
        this.showAxes = showAxes;
    }

    public void setXRange(double min, double max) {
        explicitXMin = min;
        explicitXMax = max;
    }

    public void setYRange(double min, double max) {
        explicitYMin = min;
        explicitYMax = max;
    }

    public void setSteps(double xStep, double yStep) {
        explicitXStep = xStep;
        explicitYStep = yStep;
    }

    public void setQuadrantMask(int mask) {
        quadrantMask = mask & 0xF;
    }

    // ---- 布局 ----

    @Override
    protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
        int width = Math.max(1, Math.min(explicitWidth > 0 ? explicitWidth : DEFAULT_WIDTH, availableWidth));
        int chrome = PADDING * 2 + AXIS_PAD_BOTTOM + chromeHeight(width);
        int height = Math.max(explicitHeight > 0 ? explicitHeight : DEFAULT_HEIGHT, chrome + MIN_PLOT_HEIGHT);
        sampleKey = Long.MIN_VALUE;
        return new LytRect(x, y, width, height);
    }

    /** 标题、轴标题、图例占用的高度（不含内边距与刻度区）。 */
    private int chromeHeight(int width) {
        int h = 0;
        if (title != null) {
            h += title.height() + GAP;
        }
        if (yLabel != null) {
            h += yLabel.height() + GAP;
        }
        if (xLabel != null) {
            h += xLabel.height() + GAP;
        }
        int legend = legendHeight(width - PADDING * 2 - AXIS_PAD_LEFT);
        if (legend > 0) {
            h += legend + GAP;
        }
        return h;
    }

    @Override
    protected void onLayoutMoved(int deltaX, int deltaY) {
        sampleKey = Long.MIN_VALUE;
    }

    // ---- 渲染 ----

    @Override
    public void renderBatch(RenderContext context, MultiBufferSource buffers) {
    }

    @Override
    public void render(RenderContext context) {
        GuiGraphics graphics = context.guiGraphics();
        Font font = Minecraft.getInstance().font;
        int bg = context.resolveColor(background);

        int top = bounds.y() + PADDING;
        int left = bounds.x() + PADDING;
        int right = bounds.right() - PADDING;
        int bottom = bounds.bottom() - PADDING;
        int titleY = top;
        if (title != null) {
            top += title.height() + GAP;
        }
        int yLabelY = top;
        if (yLabel != null) {
            top += yLabel.height() + GAP;
        }
        int plotLeft = left + AXIS_PAD_LEFT;
        int legendHeight = legendHeight(right - plotLeft);
        int plotBottom = bottom - AXIS_PAD_BOTTOM
                - (xLabel != null ? xLabel.height() + GAP : 0)
                - (legendHeight > 0 ? legendHeight + GAP : 0);
        if (right - plotLeft <= 16 || plotBottom - top <= 16) {
            plotRect = LytRect.empty();
            return;
        }
        LytRect plot = new LytRect(plotLeft, top, right - plotLeft, plotBottom - top);
        plotRect = plot;
        resolveRanges();
        ensureSamples(plot);
        if (autoExpandFromSamples()) {
            ensureSamples(plot);
        }

        ShapeBatch shapes = new ShapeBatch(context.poseStack());
        shapes.rect(bounds.x(), bounds.y(), bounds.width(), bounds.height(), bg);
        shapes.outline(bounds.x(), bounds.y(), bounds.width(), bounds.height(), 1f, context.resolveColor(border));
        if (showGrid) {
            drawGrid(shapes, plot, context.resolveColor(gridColor));
        }
        if (showAxes) {
            drawAxes(shapes, plot, context.resolveColor(axisColor));
        }
        for (int i = 0; i < plots.size(); i++) {
            drawCurve(shapes, plot, i, context.resolveColor(plots.get(i).color()));
        }
        List<PendingLabel> labels = new ArrayList<>();
        drawMarkedPoints(shapes, plot, context, bg);
        drawAutoPoints(shapes, plot, context, bg, labels);
        int legendTop = plot.bottom() + AXIS_PAD_BOTTOM + GAP;
        if (legendHeight > 0) {
            drawLegendSwatches(shapes, plot.x(), legendTop, right - plotLeft, context);
        }
        shapes.flush();

        int labelColor = context.resolveColor(LABEL);
        if (title != null) {
            title.draw(graphics, bounds.x() + (bounds.width() - title.width()) / 2, titleY, context.resolveColor(TITLE));
        }
        if (yLabel != null) {
            yLabel.draw(graphics, plotLeft, yLabelY, labelColor);
        }
        if (showAxes) {
            drawTickLabels(graphics, font, plot, labelColor);
        }
        for (PendingLabel label : labels) {
            graphics.drawString(font, label.text(), label.x(), label.y(), labelColor, false);
        }
        if (legendHeight > 0) {
            drawLegendLabels(graphics, font, plot.x(), legendTop, right - plotLeft, labelColor);
        }
        if (xLabel != null) {
            int labelY = legendTop + (legendHeight > 0 ? legendHeight + GAP : 0) - GAP;
            xLabel.draw(graphics, plot.x() + Math.max(0, (plot.width() - xLabel.width()) / 2), labelY, labelColor);
        }

        ShapeBatch overlay = new ShapeBatch(context.poseStack());
        drawActiveOverlay(overlay, plot, context, bg);
        overlay.flush();
    }

    private record PendingLabel(String text, int x, int y) {
    }

    private void resolveRanges() {
        double x0 = Double.isNaN(explicitXMin) ? 0d : explicitXMin;
        double x1 = Double.isNaN(explicitXMax) ? 10d : explicitXMax;
        if (x1 <= x0) {
            x1 = x0 + 1d;
        }
        double y0 = Double.isNaN(explicitYMin) ? 0d : explicitYMin;
        double y1 = Double.isNaN(explicitYMax) ? 10d : explicitYMax;
        if (y1 <= y0) {
            y1 = y0 + 1d;
        }
        if (quadrantMask != 0) {
            boolean q1 = (quadrantMask & 1) != 0;
            boolean q2 = (quadrantMask & 2) != 0;
            boolean q3 = (quadrantMask & 4) != 0;
            boolean q4 = (quadrantMask & 8) != 0;
            if ((q2 || q3) && Double.isNaN(explicitXMin)) {
                x0 = -Math.max(Math.abs(x1), 10d);
            }
            if ((q1 || q4) && Double.isNaN(explicitXMax)) {
                x1 = Math.max(Math.abs(x0), 10d);
            }
            if ((q1 || q2) && Double.isNaN(explicitYMax)) {
                y1 = Math.max(Math.abs(y0), 10d);
            }
            if ((q3 || q4) && Double.isNaN(explicitYMin)) {
                y0 = -Math.max(Math.abs(y1), 10d);
            }
        }
        xMin = x0;
        xMax = x1;
        yMin = y0;
        yMax = y1;
        xStep = step(explicitXStep, xMax - xMin);
        yStep = step(explicitYStep, yMax - yMin);
    }

    /** 用户给的刻度间距过密（超过 200 格）时退回自动间距，避免网格循环过长。 */
    private static double step(double explicit, double range) {
        return explicit > 0 && range / explicit <= 200d ? explicit : GraphMath.niceStep(range);
    }

    /** 用户没固定的 y 边界按采样结果自动扩展（例如曲线跑到负半轴）。 */
    private boolean autoExpandFromSamples() {
        if (sampleYs == null) {
            return false;
        }
        double minY = Double.POSITIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < plots.size(); i++) {
            if (plots.get(i).curve().inverse() || sampleYs[i] == null) {
                continue;
            }
            for (float sy : sampleYs[i]) {
                double dy = unmapY(sy);
                if (Double.isFinite(dy)) {
                    minY = Math.min(minY, dy);
                    maxY = Math.max(maxY, dy);
                }
            }
        }
        boolean changed = false;
        if (Double.isFinite(minY) && minY < yMin && Double.isNaN(explicitYMin)) {
            yMin = Math.floor(minY);
            changed = true;
        }
        if (Double.isFinite(maxY) && maxY > yMax && Double.isNaN(explicitYMax)) {
            yMax = Math.ceil(maxY);
            changed = true;
        }
        if (changed) {
            yStep = step(explicitYStep, yMax - yMin);
        }
        return changed;
    }

    private void ensureSamples(LytRect plot) {
        long key = plot.hashCode();
        key = key * 31L + Double.hashCode(xMin);
        key = key * 31L + Double.hashCode(xMax);
        key = key * 31L + Double.hashCode(yMin);
        key = key * 31L + Double.hashCode(yMax);
        if (key == sampleKey && sampleXs != null) {
            return;
        }
        int sampleCount = (int) Math.max(MIN_SAMPLES, Math.min(MAX_SAMPLES, plot.width() * 2L));
        sampleXs = new float[plots.size()][];
        sampleYs = new float[plots.size()][];
        for (int i = 0; i < plots.size(); i++) {
            Curve curve = plots.get(i).curve();
            float[] xs = new float[sampleCount];
            float[] ys = new float[sampleCount];
            for (int s = 0; s < sampleCount; s++) {
                double t = (double) s / (sampleCount - 1);
                if (curve.inverse()) {
                    double yVal = yMin + (yMax - yMin) * t;
                    double xVal = curve.evaluate(yVal);
                    xs[s] = Double.isFinite(xVal) ? (float) mapX(xVal) : Float.NaN;
                    ys[s] = (float) mapY(yVal);
                } else {
                    double xVal = xMin + (xMax - xMin) * t;
                    double yVal = curve.evaluate(xVal);
                    xs[s] = (float) mapX(xVal);
                    ys[s] = Double.isFinite(yVal) ? (float) mapY(yVal) : Float.NaN;
                }
            }
            sampleXs[i] = xs;
            sampleYs[i] = ys;
        }
        sampleKey = key;
    }

    private double mapX(double value) {
        return plotRect.x() + (value - xMin) / (xMax - xMin) * plotRect.width();
    }

    private double mapY(double value) {
        return plotRect.bottom() - (value - yMin) / (yMax - yMin) * plotRect.height();
    }

    private double unmapX(double screenX) {
        return xMin + (screenX - plotRect.x()) / plotRect.width() * (xMax - xMin);
    }

    private double unmapY(double screenY) {
        return yMin + (plotRect.bottom() - screenY) / plotRect.height() * (yMax - yMin);
    }

    private void drawGrid(ShapeBatch shapes, LytRect plot, int color) {
        for (double v = Math.ceil(xMin / xStep) * xStep; v <= xMax + 1e-9; v += xStep) {
            float x = (float) mapX(v);
            shapes.line(x, plot.y(), x, plot.bottom(), 1f, color);
        }
        for (double v = Math.ceil(yMin / yStep) * yStep; v <= yMax + 1e-9; v += yStep) {
            float y = (float) mapY(v);
            shapes.line(plot.x(), y, plot.right(), y, 1f, color);
        }
    }

    private void drawAxes(ShapeBatch shapes, LytRect plot, int color) {
        float axisX = (float) mapX(0d);
        if (axisX < plot.x() || axisX > plot.right()) {
            axisX = plot.x();
        }
        float axisY = (float) mapY(0d);
        if (axisY < plot.y() || axisY > plot.bottom()) {
            axisY = plot.bottom();
        }
        shapes.line(axisX, plot.y(), axisX, plot.bottom(), 1f, color);
        shapes.line(plot.x(), axisY, plot.right(), axisY, 1f, color);
    }

    private void drawTickLabels(GuiGraphics graphics, Font font, LytRect plot, int color) {
        for (double v = Math.ceil(yMin / yStep) * yStep; v <= yMax + 1e-9; v += yStep) {
            String label = GraphMath.formatTick(v);
            graphics.drawString(font, label, plot.x() - font.width(label) - GAP,
                    (int) Math.round(mapY(v)) - font.lineHeight / 2, color, false);
        }
        for (double v = Math.ceil(xMin / xStep) * xStep; v <= xMax + 1e-9; v += xStep) {
            String label = GraphMath.formatTick(v);
            int w = font.width(label);
            int lx = (int) Math.round(mapX(v)) - w / 2;
            lx = Math.max(plot.x() - w / 2, Math.min(lx, plot.right() - w / 2));
            graphics.drawString(font, label, lx, plot.bottom() + GAP, color, false);
        }
    }

    private void drawCurve(ShapeBatch shapes, LytRect plot, int index, int color) {
        float[] xs = sampleXs[index];
        float[] ys = sampleYs[index];
        if (xs == null) {
            return;
        }
        float width = LINE_WIDTH + (activePlot == index ? HIGHLIGHT_BONUS : 0f);
        float jumpLimit = plot.height() * 0.5f;
        for (int i = 0; i + 1 < xs.length; i++) {
            float x1 = xs[i];
            float y1 = ys[i];
            float x2 = xs[i + 1];
            float y2 = ys[i + 1];
            if (Float.isNaN(x1) || Float.isNaN(y1) || Float.isNaN(x2) || Float.isNaN(y2)) {
                continue;
            }
            // 跨越半个绘图区的跳变多半是渐近线，不连
            if (Math.abs(y2 - y1) > jumpLimit) {
                continue;
            }
            float[] clipped = clipSegment(plot, x1, y1, x2, y2);
            if (clipped != null) {
                shapes.line(clipped[0], clipped[1], clipped[2], clipped[3], width, color);
            }
        }
    }

    /** Liang–Barsky 裁剪到绘图区；完全在外时返回 null。 */
    @Nullable
    private static float[] clipSegment(LytRect r, float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float t0 = 0f;
        float t1 = 1f;
        float[] p = {-dx, dx, -dy, dy};
        float[] q = {x1 - r.x(), r.right() - x1, y1 - r.y(), r.bottom() - y1};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0f) {
                if (q[i] < 0f) {
                    return null;
                }
                continue;
            }
            float t = q[i] / p[i];
            if (p[i] < 0f) {
                if (t > t1) {
                    return null;
                }
                t0 = Math.max(t0, t);
            } else {
                if (t < t0) {
                    return null;
                }
                t1 = Math.min(t1, t);
            }
        }
        return new float[]{x1 + t0 * dx, y1 + t0 * dy, x1 + t1 * dx, y1 + t1 * dy};
    }

    private void drawMarkedPoints(ShapeBatch shapes, LytRect plot, RenderContext context, int ring) {
        for (GraphPoint point : points) {
            double[] res = resolvePoint(point);
            if (res == null) {
                continue;
            }
            float sx = (float) mapX(res[0]);
            float sy = (float) mapY(res[1]);
            if (insidePlot(plot, sx, sy, POINT_RADIUS)) {
                drawDot(shapes, sx, sy, POINT_RADIUS, context.resolveColor(pointColor(point)), ring);
            }
        }
    }

    private ColorValue pointColor(GraphPoint point) {
        if (point.color() != null) {
            return point.color();
        }
        int index = point.plotIndex();
        return index >= 0 && index < plots.size() ? plots.get(index).color() : TITLE;
    }

    /** {dataX, dataY}，无法求出时为 null。 */
    @Nullable
    private double[] resolvePoint(GraphPoint point) {
        double dataX;
        double dataY;
        switch (point.mode()) {
            case EXPLICIT -> {
                dataX = point.a();
                dataY = point.b();
            }
            case PLOT_AT_X -> {
                if (point.plotIndex() < 0 || point.plotIndex() >= plots.size()) {
                    return null;
                }
                Curve curve = plots.get(point.plotIndex()).curve();
                dataX = point.a();
                dataY = curve.inverse() ? Double.NaN : curve.evaluate(dataX);
            }
            case PLOT_AT_Y -> {
                if (point.plotIndex() < 0 || point.plotIndex() >= plots.size()) {
                    return null;
                }
                Curve curve = plots.get(point.plotIndex()).curve();
                dataY = point.a();
                if (curve.inverse()) {
                    dataX = curve.evaluate(dataY);
                } else {
                    double[] root = {Double.NaN};
                    GraphMath.findRoots(curve::evaluate, dataY, xMin, xMax, 1, r -> root[0] = r);
                    dataX = root[0];
                }
            }
            default -> {
                return null;
            }
        }
        return Double.isFinite(dataX) && Double.isFinite(dataY) ? new double[]{dataX, dataY} : null;
    }

    private void drawAutoPoints(ShapeBatch shapes, LytRect plot, RenderContext context, int ring, List<PendingLabel> labels) {
        autoPointHits.clear();
        Font font = Minecraft.getInstance().font;
        for (int pi = 0; pi < plots.size(); pi++) {
            GraphPlot graphPlot = plots.get(pi);
            if (!graphPlot.hasAutoPoints()) {
                continue;
            }
            Curve curve = graphPlot.curve();
            int color = context.resolveColor(graphPlot.effectivePointColor());
            List<double[]> found = new ArrayList<>();
            if (graphPlot.pointEveryX() > 0d) {
                collectAxisPoints(curve, graphPlot.pointEveryX(), true, found);
            }
            if (graphPlot.pointEveryY() > 0d && found.size() < AUTO_POINT_MAX_PER_PLOT) {
                collectAxisPoints(curve, graphPlot.pointEveryY(), false, found);
            }
            for (double[] p : found) {
                if (!Double.isFinite(p[0]) || !Double.isFinite(p[1])) {
                    continue;
                }
                float sx = (float) mapX(p[0]);
                float sy = (float) mapY(p[1]);
                if (!insidePlot(plot, sx, sy, POINT_RADIUS)) {
                    continue;
                }
                autoPointHits.add(new double[]{sx, sy, p[0], p[1], pi});
                drawDot(shapes, sx, sy, POINT_RADIUS, color, ring);
                String text = pointLabel(graphPlot.pointLabel(), p[0], p[1]);
                if (text != null) {
                    int w = font.width(text);
                    int lx = (int) sx + GAP;
                    if (lx + w > plot.right()) {
                        lx = (int) sx - w - GAP;
                    }
                    int ly = (int) sy - font.lineHeight - GAP;
                    if (ly < plot.y()) {
                        ly = (int) sy + GAP;
                    }
                    labels.add(new PendingLabel(text, lx, ly));
                }
            }
        }
    }

    /**
     * 沿某一轴每隔 step 取目标值：targetX 时找 x = k·step 处的点，否则找 y = k·step 与曲线的交点。
     */
    private void collectAxisPoints(Curve curve, double step, boolean targetX, List<double[]> out) {
        double min = targetX ? xMin : yMin;
        double max = targetX ? xMax : yMax;
        int targets = 0;
        for (double v = Math.ceil(min / step) * step; v <= max + 1e-9
                && out.size() < AUTO_POINT_MAX_PER_PLOT && targets < AUTO_POINT_MAX_TARGETS; v += step, targets++) {
            double target = v;
            boolean direct = targetX != curve.inverse();
            if (direct) {
                // 目标轴正好是自变量：直接求值
                double dependent = curve.evaluate(target);
                out.add(curve.inverse() ? new double[]{dependent, target} : new double[]{target, dependent});
                continue;
            }
            double lo = curve.inverse() ? yMin : xMin;
            double hi = curve.inverse() ? yMax : xMax;
            GraphMath.findRoots(curve::evaluate, target, lo, hi, AUTO_POINT_MAX_PER_PLOT - out.size(), independent -> {
                double dependent = curve.evaluate(independent);
                out.add(curve.inverse() ? new double[]{dependent, independent} : new double[]{independent, dependent});
            });
        }
    }

    @Nullable
    private static String pointLabel(GraphPlot.PointLabel mode, double x, double y) {
        return switch (mode) {
            case NONE -> null;
            case X -> GraphMath.formatValue(x);
            case Y -> GraphMath.formatValue(y);
            case XY -> "(" + GraphMath.formatValue(x) + ", " + GraphMath.formatValue(y) + ")";
        };
    }

    private void drawActiveOverlay(ShapeBatch shapes, LytRect plot, RenderContext context, int ring) {
        double[] point = activeDataPoint();
        if (point == null) {
            return;
        }
        float sx = (float) mapX(point[0]);
        float sy = (float) mapY(point[1]);
        if (!insidePlot(plot, sx, sy, 0f)) {
            return;
        }
        boolean preset = activePoint >= 0 || activeAutoPoint != null;
        float radius = preset ? POINT_RADIUS + 1.5f : POINT_RADIUS;
        drawDot(shapes, sx, sy, radius, context.resolveColor(activeColor()), ring);
    }

    private static void drawDot(ShapeBatch shapes, float x, float y, float radius, int color, int ring) {
        shapes.circle(x, y, radius + 1.25f, ring);
        shapes.circle(x, y, radius, color);
    }

    private static boolean insidePlot(LytRect plot, float x, float y, float margin) {
        return x >= plot.x() - margin && x <= plot.right() + margin && y >= plot.y() - margin && y <= plot.bottom() + margin;
    }

    // ---- 图例 ----

    private int legendHeight(int availableWidth) {
        Font font = Minecraft.getInstance().font;
        int rowHeight = Math.max(LEGEND_SWATCH, font.lineHeight);
        int rows = 0;
        int rowWidth = 0;
        for (GraphPlot plot : plots) {
            if (plot.label() == null || plot.label().isEmpty()) {
                continue;
            }
            int item = LEGEND_SWATCH + GAP + font.width(plot.label());
            if (rows == 0) {
                rows = 1;
                rowWidth = item;
            } else if (rowWidth + LEGEND_ITEM_GAP + item > availableWidth) {
                rows++;
                rowWidth = item;
            } else {
                rowWidth += LEGEND_ITEM_GAP + item;
            }
        }
        return rows == 0 ? 0 : rows * rowHeight + (rows - 1) * LEGEND_ROW_GAP;
    }

    private interface LegendVisitor {
        void visit(GraphPlot plot, int x, int y, int rowHeight);
    }

    private void forEachLegendItem(int left, int top, int availableWidth, LegendVisitor visitor) {
        Font font = Minecraft.getInstance().font;
        int rowHeight = Math.max(LEGEND_SWATCH, font.lineHeight);
        int x = left;
        int y = top;
        boolean first = true;
        for (GraphPlot plot : plots) {
            if (plot.label() == null || plot.label().isEmpty()) {
                continue;
            }
            int item = LEGEND_SWATCH + GAP + font.width(plot.label());
            if (!first && (x - left) + LEGEND_ITEM_GAP + item > availableWidth) {
                x = left;
                y += rowHeight + LEGEND_ROW_GAP;
                first = true;
            }
            if (!first) {
                x += LEGEND_ITEM_GAP;
            }
            visitor.visit(plot, x, y, rowHeight);
            x += item;
            first = false;
        }
    }

    private void drawLegendSwatches(ShapeBatch shapes, int left, int top, int width, RenderContext context) {
        forEachLegendItem(left, top, width, (plot, x, y, rowHeight) -> {
            float cy = y + rowHeight / 2f;
            shapes.line(x, cy, x + LEGEND_SWATCH, cy, 2f, context.resolveColor(plot.color()));
        });
    }

    private void drawLegendLabels(GuiGraphics graphics, Font font, int left, int top, int width, int color) {
        forEachLegendItem(left, top, width, (plot, x, y, rowHeight) -> graphics.drawString(font, plot.label(),
                x + LEGEND_SWATCH + GAP, y + (rowHeight - font.lineHeight) / 2, color, false));
    }

    // ---- 交互 ----

    @Override
    public boolean mouseMoved(GuideUiHost screen, int x, int y) {
        updateHover(x, y);
        return false;
    }

    @Override
    public Optional<GuideTooltip> getTooltip(float x, float y) {
        updateHover(x, y);
        double[] point = activeDataPoint();
        if (point == null) {
            return Optional.empty();
        }
        List<Component> lines = new ArrayList<>();
        if (activePoint >= 0) {
            GraphPoint marked = points.get(activePoint);
            String label = marked.label() != null && !marked.label().isEmpty()
                    ? marked.label() : I18n.get("frmc.guideme.graph.point");
            lines.add(Component.literal(label));
            lines.add(Component.literal("(" + GraphMath.formatValue(point[0]) + ", " + GraphMath.formatValue(point[1]) + ")")
                    .withStyle(s -> s.withColor(TextColor.fromRgb(0xAAAAAA))));
            return Optional.of(new TextTooltip(lines));
        }
        int plotIndex = activeAutoPoint != null ? (int) activeAutoPoint[4] : activePlot;
        if (plotIndex < 0 || plotIndex >= plots.size()) {
            return Optional.empty();
        }
        GraphPlot plot = plots.get(plotIndex);
        if (plot.label() != null && !plot.label().isEmpty()) {
            lines.add(Component.literal(plot.label()));
        }
        if (plot.showFunction()) {
            lines.add(Component.literal(plot.curve().display()));
        }
        if (plot.showValues()) {
            lines.add(Component.literal("x = " + GraphMath.formatValue(point[0]) + ", y = " + GraphMath.formatValue(point[1]))
                    .withStyle(s -> s.withColor(TextColor.fromRgb(0xAAAAAA))));
        }
        if (plot.tooltip() != null && !plot.tooltip().isEmpty()) {
            for (String line : plot.tooltip().split("\\\\n|\n")) {
                lines.add(Component.literal(line));
            }
        }
        return lines.isEmpty() ? Optional.empty() : Optional.of(new TextTooltip(lines));
    }

    @Override
    public void onMouseLeave() {
        clearActive();
    }

    private void clearActive() {
        activePlot = -1;
        activePoint = -1;
        activeAutoPoint = null;
    }

    private void updateHover(float x, float y) {
        clearActive();
        if (plotRect.isEmpty() || !plotRect.contains((int) x, (int) y)) {
            return;
        }
        // 预设点优先于曲线
        float best = POINT_HIT_RADIUS * POINT_HIT_RADIUS;
        for (int i = 0; i < points.size(); i++) {
            double[] res = resolvePoint(points.get(i));
            if (res == null) {
                continue;
            }
            float dx = x - (float) mapX(res[0]);
            float dy = y - (float) mapY(res[1]);
            if (dx * dx + dy * dy < best) {
                best = dx * dx + dy * dy;
                activePoint = i;
            }
        }
        if (activePoint >= 0) {
            return;
        }
        for (double[] hit : autoPointHits) {
            float dx = x - (float) hit[0];
            float dy = y - (float) hit[1];
            if (dx * dx + dy * dy < best) {
                best = dx * dx + dy * dy;
                activeAutoPoint = hit;
            }
        }
        if (activeAutoPoint != null || sampleXs == null) {
            return;
        }
        float bestCurve = HIT_THRESHOLD * HIT_THRESHOLD;
        float nearX = x;
        float nearY = y;
        for (int i = 0; i < plots.size(); i++) {
            float[] xs = sampleXs[i];
            float[] ys = sampleYs[i];
            if (xs == null) {
                continue;
            }
            for (int s = 0; s + 1 < xs.length; s++) {
                if (Float.isNaN(xs[s]) || Float.isNaN(ys[s]) || Float.isNaN(xs[s + 1]) || Float.isNaN(ys[s + 1])) {
                    continue;
                }
                GraphMath.nearestOnSegment(x, y, xs[s], ys[s], xs[s + 1], ys[s + 1], nearest);
                if (nearest[0] < bestCurve) {
                    bestCurve = nearest[0];
                    activePlot = i;
                    nearX = nearest[1];
                    nearY = nearest[2];
                }
            }
        }
        if (activePlot >= 0) {
            activeIndependent = plots.get(activePlot).curve().inverse() ? unmapY(nearY) : unmapX(nearX);
        }
    }

    /** 当前高亮点的数据坐标 {x, y}。 */
    @Nullable
    private double[] activeDataPoint() {
        if (activePoint >= 0 && activePoint < points.size()) {
            return resolvePoint(points.get(activePoint));
        }
        if (activeAutoPoint != null) {
            return new double[]{activeAutoPoint[2], activeAutoPoint[3]};
        }
        if (activePlot < 0 || activePlot >= plots.size()) {
            return null;
        }
        Curve curve = plots.get(activePlot).curve();
        double dependent = curve.evaluate(activeIndependent);
        if (!Double.isFinite(dependent)) {
            return null;
        }
        return curve.inverse() ? new double[]{dependent, activeIndependent} : new double[]{activeIndependent, dependent};
    }

    private ColorValue activeColor() {
        if (activePoint >= 0 && activePoint < points.size()) {
            return pointColor(points.get(activePoint));
        }
        if (activeAutoPoint != null) {
            return plots.get((int) activeAutoPoint[4]).effectivePointColor();
        }
        return plots.get(activePlot).color();
    }
}
