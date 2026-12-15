/*
 * Rasterization approach adapted from GuideNH (com.hfstudio.guidenh.guide.latex.GuideLatexRenderer,
 * GuideLatexRasterMath), Copyright (c) GuideNH contributors, LGPL-3.0. See third_party/GuideNH-NOTICE.txt.
 */
package com.y271727uy.FRMC.capability.guidemeextras.latex;

import org.scilab.forge.jlatexmath.MacroInfo;
import org.scilab.forge.jlatexmath.ParseException;
import org.scilab.forge.jlatexmath.TeXConstants;
import org.scilab.forge.jlatexmath.TeXFormula;
import org.scilab.forge.jlatexmath.TeXIcon;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * 纯 AWT 的 LaTeX 排版与栅格化，不碰 OpenGL，可在任意线程调用。
 * <p>
 * 公式一律以白色绘制，颜色在绘制时用顶点色相乘，这样同一贴图可复用于亮/暗主题；
 * 公式里的 {@code \color} 仍然生效（被主题色轻微调暗）。
 */
public final class LatexRasterizer {
    /** JLaTeXMath 排版字号；只影响排版精度，显示大小另行按行高缩放。 */
    public static final float SOURCE_SCALE = 100f;
    private static final String CALIBRATION_FORMULA = "x";
    private static final int INSET = 2;
    private static final Object LOCK = new Object();

    private static volatile boolean initialized;
    private static volatile int refHeight;

    private LatexRasterizer() {
    }

    /** 公式排版尺寸，单位为 {@link #SOURCE_SCALE} 下的像素；depth 为基线以下部分。 */
    public record Metrics(int width, int height, int depth) {
    }

    /** 解析失败；message 为 JLaTeXMath 的原始报错。 */
    public static final class LatexException extends Exception {
        public LatexException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static Metrics measure(String formula) throws LatexException {
        TeXIcon icon = createIcon(formula);
        return new Metrics(Math.max(1, icon.getIconWidth()), Math.max(1, icon.getIconHeight()),
                Math.max(0, (int) Math.ceil(icon.getTrueIconDepth())));
    }

    /** {@code x} 的排版高度，作为“一行文字高”的参照。 */
    public static int referenceHeight() {
        int cached = refHeight;
        if (cached > 0) {
            return cached;
        }
        try {
            cached = Math.max(1, createIcon(CALIBRATION_FORMULA).getIconHeight());
        } catch (LatexException e) {
            cached = 16;
        }
        refHeight = cached;
        return cached;
    }

    /**
     * 以 {@code targetW x targetH} 像素栅格化，返回非预乘 ARGB。
     * 缩放作用在矢量绘制阶段而不是位图上，细笔画（分数线、负号）的覆盖率才正确。
     */
    public static int[] rasterize(String formula, int targetW, int targetH) throws LatexException {
        TeXIcon icon = createIcon(formula);
        int iconW = Math.max(1, icon.getIconWidth());
        int iconH = Math.max(1, icon.getIconHeight());
        int w = Math.max(1, targetW);
        int h = Math.max(1, targetH);

        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            // 背景用 alpha 0 的白色：抗锯齿边缘与 mip 平均时都不会混进黑边
            g.setComposite(AlphaComposite.Src);
            g.setColor(new Color(255, 255, 255, 0));
            g.fillRect(0, 0, w, h);
            g.setComposite(AlphaComposite.SrcOver);

            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            // 半透明贴图上 LCD 次像素抗锯齿无意义，用灰度覆盖率
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);

            if (w != iconW || h != iconH) {
                g.scale((double) w / iconW, (double) h / iconH);
            }
            icon.paintIcon(null, g, 0, 0);
        } finally {
            g.dispose();
        }
        return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    /**
     * 物理像素/GUI 单位的倍率向上取到粗粒度档位，缩放动画时不必每帧重新栅格化；
     * 向上取保证贴图只会被缩小（由 mip 链处理），不会被放大变糊。
     */
    public static float quantizePixelScale(float scale) {
        if (!(scale > 1f)) {
            return 1f;
        }
        float step = scale <= 4f ? 0.5f : 1f;
        return Math.min(16f, (float) Math.ceil(scale / step - 1.0e-4f) * step);
    }

    /**
     * 按 alpha 加权的面积平均降采样（非预乘 ARGB），用于生成 mip 链。
     * 奇数尾行/尾列并入最后一个目标像素，不丢覆盖率。
     */
    public static int[] downsample(int[] src, int srcW, int srcH, int dstW, int dstH) {
        int[] dst = new int[dstW * dstH];
        for (int dy = 0; dy < dstH; dy++) {
            int sy0 = dy * srcH / dstH;
            int sy1 = Math.max(sy0 + 1, (dy + 1) * srcH / dstH);
            for (int dx = 0; dx < dstW; dx++) {
                int sx0 = dx * srcW / dstW;
                int sx1 = Math.max(sx0 + 1, (dx + 1) * srcW / dstW);
                long a = 0;
                long r = 0;
                long gr = 0;
                long b = 0;
                int n = 0;
                for (int sy = sy0; sy < sy1; sy++) {
                    int row = sy * srcW;
                    for (int sx = sx0; sx < sx1; sx++) {
                        int p = src[row + sx];
                        int pa = (p >>> 24) & 0xFF;
                        a += pa;
                        r += (long) ((p >> 16) & 0xFF) * pa;
                        gr += (long) ((p >> 8) & 0xFF) * pa;
                        b += (long) (p & 0xFF) * pa;
                        n++;
                    }
                }
                int outA = (int) ((a + (n >> 1)) / n);
                int outR = 255;
                int outG = 255;
                int outB = 255;
                if (a > 0) {
                    outR = (int) (r / a);
                    outG = (int) (gr / a);
                    outB = (int) (b / a);
                }
                dst[dy * dstW + dx] = outA << 24 | outR << 16 | outG << 8 | outB;
            }
        }
        return dst;
    }

    private static TeXIcon createIcon(String formula) throws LatexException {
        ensureInitialized();
        try {
            // JLaTeXMath 内部有静态解析状态，串行化以免跨线程（页面编译 vs 渲染）互相干扰
            synchronized (LOCK) {
                TeXFormula texFormula = new TeXFormula(formula);
                TeXIcon icon = texFormula.new TeXIconBuilder()
                        .setStyle(TeXConstants.STYLE_DISPLAY)
                        .setSize(SOURCE_SCALE)
                        .setFGColor(Color.WHITE)
                        .build();
                icon.setInsets(new Insets(INSET, INSET, INSET, INSET));
                icon.setForeground(Color.WHITE);
                return icon;
            }
        } catch (ParseException e) {
            throw new LatexException(e.getMessage(), e);
        } catch (RuntimeException | LinkageError e) {
            String message = e.getMessage();
            throw new LatexException(message == null ? e.getClass().getSimpleName() : message, e);
        }
    }

    private static void ensureInitialized() {
        if (initialized) {
            return;
        }
        synchronized (LOCK) {
            if (initialized) {
                return;
            }
            LatexFonts.ensureRegistered();
            // 首次使用时初始化内置命令表；去掉会读取外部文件的 \includegraphics
            new TeXFormula();
            MacroInfo.Commands.remove("includegraphics");
            initialized = true;
        }
    }
}
