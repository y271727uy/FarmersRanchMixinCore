/*
 * Screen-resolution rasterization and caching adapted from GuideNH
 * (com.hfstudio.guidenh.guide.latex.GuideLatexRenderer, GuideLatexTextureCache),
 * Copyright (c) GuideNH contributors, LGPL-3.0. See third_party/GuideNH-NOTICE.txt.
 */
package com.y271727uy.FRMC.capability.guidemeextras.latex;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.slf4j.Logger;

import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 按屏幕实际像素栅格化公式并缓存贴图：分辨率 = 显示尺寸 × GUI 缩放 × 当前矩阵缩放，
 * 指南整体放大时也重新生成对应分辨率，而不是拉伸小图。
 */
public final class LatexRenderer {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_METRICS_ENTRIES = 512;
    private static final int MAX_TEXTURE_ENTRIES = 96;
    /** 约 128 MiB 显存（RGBA8，未计 mip 的 1/3 额外开销）。 */
    private static final long MAX_TEXTURE_PIXELS = 32L * 1024 * 1024;

    private static final Map<String, Object> METRICS = Collections.synchronizedMap(lru(MAX_METRICS_ENTRIES));
    /** 只在渲染线程访问。 */
    private static final LinkedHashMap<TextureKey, LatexTexture> TEXTURES = new LinkedHashMap<>(32, 0.75f, true);
    private static long texturePixels;

    private LatexRenderer() {
    }

    private record TextureKey(String formula, int width, int height) {
    }

    /** 显示布局，单位为 GUI 像素；baselineOffset 为公式顶边到数学基线的距离。 */
    public record Layout(int width, int height, int baselineOffset) {
    }

    /**
     * 按给定的“一行字高”和用户缩放计算显示尺寸。任意线程可调用。
     *
     * @throws LatexRasterizer.LatexException 公式无法解析
     */
    public static Layout layout(String formula, int lineHeight, float userScale) throws LatexRasterizer.LatexException {
        LatexRasterizer.Metrics metrics = metrics(formula);
        double factor = (double) lineHeight * userScale / LatexRasterizer.referenceHeight();
        int width = (int) Math.max(1, Math.ceil(metrics.width() * factor));
        int height = (int) Math.max(1, Math.ceil(metrics.height() * factor));
        int depth = (int) Math.round(metrics.depth() * factor);
        return new Layout(width, height, Math.max(0, height - depth));
    }

    /** 只解析不缓存贴图，用于编译期校验。 */
    public static LatexRasterizer.Metrics metrics(String formula) throws LatexRasterizer.LatexException {
        Object cached = METRICS.get(formula);
        if (cached instanceof LatexRasterizer.Metrics metrics) {
            return metrics;
        }
        if (cached instanceof String error) {
            throw new LatexRasterizer.LatexException(error, null);
        }
        try {
            LatexRasterizer.Metrics metrics = LatexRasterizer.measure(formula);
            METRICS.put(formula, metrics);
            return metrics;
        } catch (LatexRasterizer.LatexException e) {
            METRICS.put(formula, e.getMessage() == null ? "" : e.getMessage());
            throw e;
        }
    }

    /**
     * 在 {@code (x, y)} 处以 {@code width x height} GUI 像素绘制公式，顶点色为 {@code argbTint}。
     * 必须在渲染线程调用；失败时什么也不画并返回 false。
     */
    public static boolean draw(PoseStack poseStack, String formula, float x, float y, int width, int height, int argbTint) {
        if (width <= 0 || height <= 0 || (argbTint >>> 24) == 0) {
            return false;
        }
        Matrix4f pose = poseStack.last().pose();
        float scaleX = (float) Math.hypot(pose.m00(), pose.m01());
        float scaleY = (float) Math.hypot(pose.m10(), pose.m11());
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        long texW = (long) Math.ceil(width * LatexRasterizer.quantizePixelScale((float) (guiScale * sanitize(scaleX))));
        long texH = (long) Math.ceil(height * LatexRasterizer.quantizePixelScale((float) (guiScale * sanitize(scaleY))));
        int maxSize = Math.max(1024, RenderSystem.maxSupportedTextureSize());
        if (texW > maxSize || texH > maxSize) {
            double shrink = Math.min((double) maxSize / texW, (double) maxSize / texH);
            texW = Math.max(1, (long) Math.floor(texW * shrink));
            texH = Math.max(1, (long) Math.floor(texH * shrink));
        }

        LatexTexture texture = texture(formula, (int) texW, (int) texH);
        if (texture == null) {
            return false;
        }

        int a = (argbTint >>> 24) & 0xFF;
        int r = (argbTint >> 16) & 0xFF;
        int g = (argbTint >> 8) & 0xFF;
        int b = argbTint & 0xFF;
        float x2 = x + width;
        float y2 = y + height;

        RenderSystem.setShaderTexture(0, texture.getId());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        builder.vertex(pose, x, y, 0).uv(0, 0).color(r, g, b, a).endVertex();
        builder.vertex(pose, x, y2, 0).uv(0, 1).color(r, g, b, a).endVertex();
        builder.vertex(pose, x2, y2, 0).uv(1, 1).color(r, g, b, a).endVertex();
        builder.vertex(pose, x2, y, 0).uv(1, 0).color(r, g, b, a).endVertex();
        BufferUploader.drawWithShader(builder.end());
        return true;
    }

    private static LatexTexture texture(String formula, int width, int height) {
        TextureKey key = new TextureKey(formula, width, height);
        LatexTexture cached = TEXTURES.get(key);
        if (cached != null) {
            return cached;
        }
        try {
            metrics(formula); // 已知解析失败的公式直接跳过
            int[] pixels = LatexRasterizer.rasterize(formula, width, height);
            LatexTexture texture = new LatexTexture(pixels, width, height);
            TEXTURES.put(key, texture);
            texturePixels += texture.pixelCount();
            evict(key);
            return texture;
        } catch (LatexRasterizer.LatexException e) {
            return null;
        } catch (RuntimeException e) {
            LOGGER.warn("[FRMC/GuideME] Failed to rasterize LaTeX formula '{}'", formula, e);
            METRICS.put(formula, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            return null;
        }
    }

    private static void evict(TextureKey keep) {
        Iterator<Map.Entry<TextureKey, LatexTexture>> it = TEXTURES.entrySet().iterator();
        while ((TEXTURES.size() > MAX_TEXTURE_ENTRIES || texturePixels > MAX_TEXTURE_PIXELS) && it.hasNext()) {
            Map.Entry<TextureKey, LatexTexture> eldest = it.next();
            if (eldest.getKey().equals(keep)) {
                continue;
            }
            texturePixels -= eldest.getValue().pixelCount();
            eldest.getValue().close();
            it.remove();
        }
    }

    private static float sanitize(float scale) {
        return Float.isFinite(scale) && scale > 0.01f ? scale : 1f;
    }

    private static <K, V> LinkedHashMap<K, V> lru(int max) {
        return new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > max;
            }
        };
    }
}
