package com.y271727uy.FRMC.capability.guidemeextras.latex;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * 一条公式在某个分辨率下的贴图，带完整的面积平均 mip 链：
 * 文档被缩小绘制时细笔画也不会断。必须在渲染线程创建与关闭。
 */
public final class LatexTexture extends AbstractTexture {
    private final int width;
    private final int height;

    public LatexTexture(int[] argb, int width, int height) {
        RenderSystem.assertOnRenderThreadOrInit();
        this.width = width;
        this.height = height;

        // prepareImage 按 w>>i、h>>i 分配各级，短边到 1 就必须停：再往下会分配 0 尺寸的级别，
        // mip 链不完整，GL 把整张贴图当成不完整纹理采样成纯黑
        int maxLevel = 31 - Integer.numberOfLeadingZeros(Math.min(width, height));
        TextureUtil.prepareImage(getId(), maxLevel, width, height);

        int[] levelPixels = argb;
        int levelW = width;
        int levelH = height;
        for (int level = 0; level <= maxLevel; level++) {
            try (NativeImage image = toNativeImage(levelPixels, levelW, levelH)) {
                // blur=true + mipmap=true -> LINEAR / LINEAR_MIPMAP_LINEAR；clamp 防止边缘采到对侧
                image.upload(level, 0, 0, 0, 0, levelW, levelH, true, true, maxLevel > 0, false);
            }
            if (level == maxLevel) {
                break;
            }
            int nextW = levelW >> 1;
            int nextH = levelH >> 1;
            levelPixels = LatexRasterizer.downsample(levelPixels, levelW, levelH, nextW, nextH);
            levelW = nextW;
            levelH = nextH;
        }
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** 贴图像素占用，供缓存按预算淘汰。 */
    public long pixelCount() {
        return (long) width * height;
    }

    @Override
    public void load(ResourceManager resourceManager) {
        // 运行时生成，不从资源包加载
    }

    private static NativeImage toNativeImage(int[] argb, int w, int h) {
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int p = argb[row + x];
                // NativeImage 的像素是 ABGR
                int abgr = (p & 0xFF00FF00) | ((p >> 16) & 0xFF) | ((p & 0xFF) << 16);
                image.setPixelRGBA(x, y, abgr);
            }
        }
        return image;
    }
}
