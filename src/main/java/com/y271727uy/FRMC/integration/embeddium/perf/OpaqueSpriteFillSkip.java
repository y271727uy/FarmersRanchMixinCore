package com.y271727uy.FRMC.integration.embeddium.perf;

import com.mojang.blaze3d.platform.NativeImage;
import me.jellysquid.mods.sodium.client.util.NativeImageHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.system.MemoryUtil;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Embeddium 的 sodium$fillInTransparentPixelColors 会先对每个不透明像素做 sRGB→线性换算求平均色，
 * 再把 alpha=0 的像素 RGB 改成平均色。没有 alpha=0 像素的贴图第二遍什么都不写，整套计算是白做的，
 * 这里先用整数扫一遍 alpha，找不到全透明像素就跳过，结果与原实现逐字节一致。
 */
public final class OpaqueSpriteFillSkip {
    private static final Logger LOGGER = LogManager.getLogger("FRMC-OpaqueSpriteFillSkip");
    private static final AtomicInteger CHECKED = new AtomicInteger();
    private static final AtomicInteger SKIPPED = new AtomicInteger();

    private OpaqueSpriteFillSkip() {
    }

    /** 与 Embeddium 原实现读取方式相同：RGBA 格式，像素按 ABGR int 读取，alpha 在最高字节。 */
    public static boolean hasFullyTransparentPixel(NativeImage image) {
        long pointer = NativeImageHelper.getPointerRGBA(image);
        int pixels = image.getWidth() * image.getHeight();
        for (int i = 0; i < pixels; i++) {
            if ((MemoryUtil.memGetInt(pointer + i * 4L) >>> 24) == 0) {
                return true;
            }
        }
        return false;
    }

    public static void record(boolean skipped) {
        int checked = CHECKED.incrementAndGet();
        int skippedCount = skipped ? SKIPPED.incrementAndGet() : SKIPPED.get();
        if (checked % 2000 == 0) {
            LOGGER.debug("Opaque sprite fill skip: {} of {} sprites had no fully transparent pixel", skippedCount, checked);
        }
    }
}
