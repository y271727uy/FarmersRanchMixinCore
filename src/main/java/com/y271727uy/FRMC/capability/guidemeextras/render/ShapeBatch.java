package com.y271727uy.FRMC.capability.guidemeextras.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

import java.util.Arrays;

/**
 * 浮点坐标的线段、圆和矩形，一次性提交为一个三角形批次。
 * <p>
 * 原版 GUI 只有整数矩形，斜线会出现锯齿台阶。这里每个图形都按浮点坐标生成，
 * 边缘再加一圈约 1 物理像素宽、alpha 渐变到 0 的羽化带，相当于解析式抗锯齿，
 * 不依赖 MSAA。
 */
public final class ShapeBatch {
    private static final int CIRCLE_SEGMENTS = 24;

    private final PoseStack poseStack;
    /** 1 个物理像素对应的 GUI 单位长度。 */
    private final float feather;
    /** 每个顶点 x, y。 */
    private float[] positions = new float[2 * 768];
    private int[] colors = new int[768];
    private int count;

    public ShapeBatch(PoseStack poseStack) {
        this.poseStack = poseStack;
        Matrix4f pose = poseStack.last().pose();
        float scale = (float) Math.hypot(pose.m00(), pose.m01());
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        double pixelsPerUnit = guiScale * (Float.isFinite(scale) && scale > 0.01f ? scale : 1f);
        this.feather = (float) (1d / Math.max(0.25d, pixelsPerUnit));
    }

    /** 宽度为 {@code width} GUI 单位的线段，两侧带羽化。 */
    public void line(float x1, float y1, float x2, float y2, float width, int argb) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-4f || (argb >>> 24) == 0) {
            return;
        }
        float nx = -dy / len;
        float ny = dx / len;
        // 线宽小于一个物理像素时不再变细，改为降低不透明度，细线不会断续闪烁
        float half = Math.max(width, feather) * 0.5f;
        int core = width < feather ? scaleAlpha(argb, width / feather) : argb;
        float inner = Math.max(0f, half - feather * 0.5f);
        float outer = half + feather * 0.5f;
        int clear = argb & 0x00FFFFFF;

        quad(x1 + nx * inner, y1 + ny * inner, core, x2 + nx * inner, y2 + ny * inner, core,
                x2 - nx * inner, y2 - ny * inner, core, x1 - nx * inner, y1 - ny * inner, core);
        quad(x1 + nx * outer, y1 + ny * outer, clear, x2 + nx * outer, y2 + ny * outer, clear,
                x2 + nx * inner, y2 + ny * inner, core, x1 + nx * inner, y1 + ny * inner, core);
        quad(x1 - nx * inner, y1 - ny * inner, core, x2 - nx * inner, y2 - ny * inner, core,
                x2 - nx * outer, y2 - ny * outer, clear, x1 - nx * outer, y1 - ny * outer, clear);
    }

    /** 实心圆，边缘羽化。 */
    public void circle(float cx, float cy, float radius, int argb) {
        if (radius <= 0f || (argb >>> 24) == 0) {
            return;
        }
        float inner = Math.max(0f, radius - feather * 0.5f);
        float outer = radius + feather * 0.5f;
        int clear = argb & 0x00FFFFFF;
        float prevCos = 1f;
        float prevSin = 0f;
        for (int i = 1; i <= CIRCLE_SEGMENTS; i++) {
            double angle = Math.PI * 2d * i / CIRCLE_SEGMENTS;
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            triangle(cx, cy, argb,
                    cx + prevCos * inner, cy + prevSin * inner, argb,
                    cx + cos * inner, cy + sin * inner, argb);
            quad(cx + prevCos * inner, cy + prevSin * inner, argb, cx + prevCos * outer, cy + prevSin * outer, clear,
                    cx + cos * outer, cy + sin * outer, clear, cx + cos * inner, cy + sin * inner, argb);
            prevCos = cos;
            prevSin = sin;
        }
    }

    /** 轴对齐矩形（不羽化，用于背景、色块）。 */
    public void rect(float x, float y, float width, float height, int argb) {
        if (width <= 0f || height <= 0f || (argb >>> 24) == 0) {
            return;
        }
        quad(x, y, argb, x, y + height, argb, x + width, y + height, argb, x + width, y, argb);
    }

    /** 矩形描边，线宽 {@code width}，画在矩形内侧。 */
    public void outline(float x, float y, float width, float height, float lineWidth, int argb) {
        rect(x, y, width, lineWidth, argb);
        rect(x, y + height - lineWidth, width, lineWidth, argb);
        rect(x, y + lineWidth, lineWidth, height - lineWidth * 2, argb);
        rect(x + width - lineWidth, y + lineWidth, lineWidth, height - lineWidth * 2, argb);
    }

    /** 提交并清空。渲染线程调用。 */
    public void flush() {
        if (count == 0) {
            return;
        }
        Matrix4f pose = poseStack.last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < count; i++) {
            int argb = colors[i];
            builder.vertex(pose, positions[i * 2], positions[i * 2 + 1], 0f)
                    .color((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, (argb >>> 24) & 0xFF)
                    .endVertex();
        }
        BufferUploader.drawWithShader(builder.end());
        RenderSystem.enableCull();
        count = 0;
    }

    private void quad(float ax, float ay, int ac, float bx, float by, int bc,
                      float cx, float cy, int cc, float dx, float dy, int dc) {
        triangle(ax, ay, ac, bx, by, bc, cx, cy, cc);
        triangle(ax, ay, ac, cx, cy, cc, dx, dy, dc);
    }

    private void triangle(float ax, float ay, int ac, float bx, float by, int bc, float cx, float cy, int cc) {
        ensureCapacity(3);
        put(ax, ay, ac);
        put(bx, by, bc);
        put(cx, cy, cc);
    }

    private void put(float x, float y, int argb) {
        positions[count * 2] = x;
        positions[count * 2 + 1] = y;
        colors[count] = argb;
        count++;
    }

    private void ensureCapacity(int extra) {
        int needed = count + extra;
        if (needed > colors.length) {
            int size = Math.max(needed, colors.length * 2);
            colors = Arrays.copyOf(colors, size);
            positions = Arrays.copyOf(positions, size * 2);
        }
    }

    private static int scaleAlpha(int argb, float factor) {
        int alpha = Math.round(((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, factor)));
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
