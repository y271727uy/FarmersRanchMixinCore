package com.y271727uy.FRMC.integration.stellarview;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.BlendMode;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.integration.oculus.OculusIntegration;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.povstalec.stellarview.common.util.Color;
import net.povstalec.stellarview.common.util.SphericalCoords;
import net.povstalec.stellarview.common.util.UV;
import org.joml.Matrix4f;
import org.joml.Quaterniond;
import org.joml.Vector3f;
import org.slf4j.Logger;

import java.lang.reflect.Field;

/**
 * 把 Stellar View {@code TexturedObjectRenderer.renderOnSphere} 的逐层绘制攒成一次绘制。
 *
 * <p>原实现每层：设置混合（加法或普通透明）、着色器颜色、贴图，生成一个四边形，单独上传并绘制。这里照样计算
 * 四个角（同一套四元数运算），但写进一个共享缓冲：贴图换成图集坐标，着色器颜色写进顶点，混合方式写进顶点标记。
 * 着色器输出预乘 alpha，配合统一的 {@code ONE, ONE_MINUS_SRC_ALPHA} 混合：
 * <ul>
 *   <li>普通层输出 (rgb·a, a)，等价于原来的 {@code SRC_ALPHA, ONE_MINUS_SRC_ALPHA}；</li>
 *   <li>加法层输出 (rgb·a, 0)，等价于原来的 {@code SRC_ALPHA, ONE}。</li>
 * </ul>
 * 一次绘制里的图元按提交顺序混合，所以画面和逐个绘制相同（只有帧缓冲的 alpha 通道在加法层处有差异，天空不用它）。
 *
 * <p>任何别的绘制发生前（{@code BufferUploader.drawWithShader}、Stellar View 星星/尘埃缓冲的 {@code bind}），以及
 * 天体绘制结束时，先把攒着的画掉，保持先后顺序。下列情况不合批，先 flush 再走原路径：着色器不是原版
 * {@code position_tex}、贴图不在图集里、UV 超出 0..1、矩阵变了、光影包启用、合批着色器不可用。
 *
 * <p>只在渲染线程使用。
 */
public final class SkyObjectBatcher {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final VertexFormat FORMAT = DefaultVertexFormat.PARTICLE;
    /** 顶点里的 alpha 用 UV2.x 表示（short），精度 1/4096，最大约 8，比颜色字节精度高，也能表示大于 1 的亮度。 */
    private static final float ALPHA_SCALE = 4096.0F;

    private static final BufferBuilder BUFFER = new BufferBuilder(256 * 4 * FORMAT.getVertexSize());
    private static final Matrix4f MODEL_VIEW = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final float[] U = new float[4];
    private static final float[] V = new float[4];
    private static final Vector3f[] CORNERS = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};

    private static int batchedQuads;
    private static boolean loggedActive;

    // 统计：每 10 秒往 debug.log 写一行天空耗时，用来对比合批开关。只有两次 nanoTime 和几个计数。
    private static final long STATS_INTERVAL_NANOS = 10_000_000_000L;
    private static long skyStart;
    private static long statsWindowStart;
    private static long skyNanos;
    private static int skyFrames;
    private static int statsQuads;
    private static int statsFlushes;

    static {
        SkyBatchState.flusher = SkyObjectBatcher::flush;
    }

    private SkyObjectBatcher() {
    }

    /** {@code ViewCenter.renderSky} 开始。 */
    public static void beginSky() {
        skyStart = System.nanoTime();
        SkyBatchState.active = SkyBatchState.shader != null
                && StellarViewRenderConfig.batchSkyObjects()
                && !OculusIntegration.isShaderPackInUse();
        if (SkyBatchState.active && !loggedActive) {
            loggedActive = true;
            LOGGER.info("Stellar View sky batching active");
        }
    }

    /** 天体绘制结束（{@code renderSkyObjectsFrom} 返回）。 */
    public static void endSkyObjects() {
        flush();
    }

    /** {@code ViewCenter.renderSky} 结束：画掉剩余的，并在有新贴图时重建图集。 */
    public static void endSky() {
        flush();
        boolean wasActive = SkyBatchState.active;
        SkyBatchState.active = false;
        if (wasActive) {
            SkyObjectAtlas.rebuildIfNeeded();
        }
        recordSkyFrame(wasActive);
    }

    private static void recordSkyFrame(boolean batching) {
        long now = System.nanoTime();
        skyNanos += now - skyStart;
        skyFrames++;
        if (statsWindowStart == 0L) {
            statsWindowStart = now;
        } else if (now - statsWindowStart >= STATS_INTERVAL_NANOS) {
            LOGGER.debug("Stellar View sky stats: batching={} frames={} avgSkyMicros={} quadsPerFrame={} drawsPerFrame={}",
                    batching, skyFrames, skyNanos / 1000L / skyFrames,
                    String.format("%.1f", (double) statsQuads / skyFrames), String.format("%.1f", (double) statsFlushes / skyFrames));
            statsWindowStart = now;
            skyNanos = 0L;
            skyFrames = 0;
            statsQuads = 0;
            statsFlushes = 0;
        }
    }

    /**
     * 尝试把这一层放进合批缓冲。返回 true 表示已处理（调用方应跳过原实现）；false 表示走原路径
     * （此前攒着的已经画掉，顺序不变）。参数与 {@code renderOnSphere} 相同。
     */
    public static boolean tryEnqueue(Color.FloatRGBA rgba, Color.FloatRGBA secondaryRGBA, ResourceLocation texture,
                                     UV.Quad uv, Matrix4f lastMatrix, SphericalCoords sphericalCoords, long ticks,
                                     float brightness, float size, float rotation, boolean shouldBlend) {
        if (!SkyBatchState.active || SkyBatchState.flushing) {
            return false;
        }
        if (RenderSystem.getShader() != GameRenderer.getPositionTexShader()) {
            flush();
            return false;
        }
        float[] rect = SkyObjectAtlas.rect(texture);
        if (rect == null || SkyObjectAtlas.textureId() == 0) {
            flush();
            return false;
        }
        U[0] = uv.topRight().u(ticks);
        V[0] = uv.topRight().v(ticks);
        U[1] = uv.bottomRight().u(ticks);
        V[1] = uv.bottomRight().v(ticks);
        U[2] = uv.bottomLeft().u(ticks);
        V[2] = uv.bottomLeft().v(ticks);
        U[3] = uv.topLeft().u(ticks);
        V[3] = uv.topLeft().v(ticks);
        for (int i = 0; i < 4; i++) {
            // 原实现用 REPEAT 环绕；超出 0..1 的 UV 在图集里会取到别的贴图，这种层不合批。
            if (U[i] < 0.0F || U[i] > 1.0F || V[i] < 0.0F || V[i] > 1.0F) {
                flush();
                return false;
            }
        }
        if (SkyBatchState.pending
                && (!MODEL_VIEW.equals(RenderSystem.getModelViewMatrix()) || !PROJECTION.equals(RenderSystem.getProjectionMatrix()))) {
            flush();
        }

        // 与原实现相同的角点计算。
        CORNERS[0].set(size, 100.0F, size);
        CORNERS[1].set(-size, 100.0F, size);
        CORNERS[2].set(-size, 100.0F, -size);
        CORNERS[3].set(size, 100.0F, -size);
        Quaterniond quaternion = new Quaterniond().rotateY(sphericalCoords.theta);
        quaternion.mul(new Quaterniond().rotateX(sphericalCoords.phi));
        quaternion.mul(new Quaterniond().rotateY(rotation));
        for (Vector3f corner : CORNERS) {
            quaternion.transform(corner);
        }

        float red = (float) (rgba.red() * secondaryRGBA.red());
        float green = (float) (rgba.green() * secondaryRGBA.green());
        float blue = (float) (rgba.blue() * secondaryRGBA.blue());
        float alpha = (float) (brightness * rgba.alpha() * secondaryRGBA.alpha());

        // 保留原实现留下的渲染状态：着色器颜色、0 号贴图、结束时的默认混合。
        RenderSystem.setShaderColor(red, green, blue, alpha);
        RenderSystem.setShaderTexture(0, SkyObjectAtlas.glTextureId(texture));
        RenderSystem.defaultBlendFunc();

        if (!SkyBatchState.pending) {
            BUFFER.begin(VertexFormat.Mode.QUADS, FORMAT);
            MODEL_VIEW.set(RenderSystem.getModelViewMatrix());
            PROJECTION.set(RenderSystem.getProjectionMatrix());
            SkyBatchState.pending = true;
        }
        int alphaBits = Math.round(Math.max(0.0F, Math.min(alpha, 32767.0F / ALPHA_SCALE)) * ALPHA_SCALE);
        int mode = shouldBlend ? 1 : 0;
        float du = rect[2] - rect[0];
        float dv = rect[3] - rect[1];
        for (int i = 0; i < 4; i++) {
            Vector3f corner = CORNERS[i];
            BUFFER.vertex(lastMatrix, corner.x, corner.y, corner.z)
                    .uv(rect[0] + U[i] * du, rect[1] + V[i] * dv)
                    .color(red, green, blue, 1.0F)
                    .uv2(alphaBits, mode)
                    .endVertex();
        }
        batchedQuads++;
        statsQuads++;
        return true;
    }

    /** 画掉攒着的四边形，并恢复调用前的着色器、0 号贴图、混合状态。 */
    static void flush() {
        if (!SkyBatchState.pending || SkyBatchState.flushing) {
            return;
        }
        SkyBatchState.flushing = true;
        try {
            BufferBuilder.RenderedBuffer rendered = BUFFER.end();
            ShaderInstance previousShader = RenderSystem.getShader();
            int previousTexture = RenderSystem.getShaderTexture(0);
            BlendSnapshot blend = BlendSnapshot.capture();

            RenderSystem.setShader(() -> SkyBatchState.shader);
            RenderSystem.setShaderTexture(0, SkyObjectAtlas.textureId());
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            BufferUploader.drawWithShader(rendered);
            statsFlushes++;

            blend.restore();
            RenderSystem.setShaderTexture(0, previousTexture);
            RenderSystem.setShader(() -> previousShader);
        } finally {
            SkyBatchState.pending = false;
            SkyBatchState.flushing = false;
        }
    }

    /** 调试用：累计合批的四边形数。 */
    public static int batchedQuads() {
        return batchedQuads;
    }

    /**
     * {@code GlStateManager} 不提供混合状态的读取接口；用反射读它的缓存（与 GL 实际状态一致，不需要 glGet）。
     * 读不到时退回"默认混合 + 启用"，这正是 Stellar View 天体绘制期间的状态。
     *
     * <p>另外保存 {@code BlendMode.lastApplied}：合批着色器的 {@code BlendMode} 会在 {@code apply()} 时把自己记成
     * "上次应用的"，若不恢复，之后第一个默认（不透明）{@code BlendMode} 的着色器会因为"与上次不同"而关闭混合，
     * 打乱 Stellar View 后续的绘制。恢复后全局状态就和合批从未发生一样。
     */
    private record BlendSnapshot(boolean enabled, int srcRgb, int dstRgb, int srcAlpha, int dstAlpha, Object lastApplied) {
        private static final Field LAST_APPLIED = findLastApplied();
        private static final Field BLEND;
        private static final Field MODE;
        private static final Field ENABLED;
        private static final Field SRC_RGB;
        private static final Field DST_RGB;
        private static final Field SRC_ALPHA;
        private static final Field DST_ALPHA;

        static {
            Field blend = null;
            Field mode = null;
            Field enabled = null;
            Field srcRgb = null;
            Field dstRgb = null;
            Field srcAlpha = null;
            Field dstAlpha = null;
            try {
                blend = GlStateManager.class.getDeclaredField("BLEND");
                blend.setAccessible(true);
                Class<?> blendState = blend.getType();
                mode = ObfuscationReflectionHelper.findField(blendState, "f_84577_");
                srcRgb = ObfuscationReflectionHelper.findField(blendState, "f_84578_");
                dstRgb = ObfuscationReflectionHelper.findField(blendState, "f_84579_");
                srcAlpha = ObfuscationReflectionHelper.findField(blendState, "f_84580_");
                dstAlpha = ObfuscationReflectionHelper.findField(blendState, "f_84581_");
                enabled = ObfuscationReflectionHelper.findField(mode.getType(), "f_84586_");
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOGGER.warn("Stellar View sky batching: cannot read GL blend state, assuming Stellar View's defaults", e);
                blend = null;
            }
            BLEND = blend;
            MODE = mode;
            ENABLED = enabled;
            SRC_RGB = srcRgb;
            DST_RGB = dstRgb;
            SRC_ALPHA = srcAlpha;
            DST_ALPHA = dstAlpha;
        }

        private static Field findLastApplied() {
            try {
                return ObfuscationReflectionHelper.findField(BlendMode.class, "f_85499_");
            } catch (RuntimeException e) {
                LOGGER.warn("Stellar View sky batching: cannot access BlendMode.lastApplied", e);
                return null;
            }
        }

        static BlendSnapshot capture() {
            Object lastApplied = null;
            if (LAST_APPLIED != null) {
                try {
                    lastApplied = LAST_APPLIED.get(null);
                } catch (ReflectiveOperationException e) {
                    // ignore
                }
            }
            if (BLEND != null) {
                try {
                    Object state = BLEND.get(null);
                    return new BlendSnapshot(ENABLED.getBoolean(MODE.get(state)), SRC_RGB.getInt(state),
                            DST_RGB.getInt(state), SRC_ALPHA.getInt(state), DST_ALPHA.getInt(state), lastApplied);
                } catch (ReflectiveOperationException e) {
                    // fall through
                }
            }
            return new BlendSnapshot(true, GlStateManager.SourceFactor.SRC_ALPHA.value,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA.value, GlStateManager.SourceFactor.ONE.value,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA.value, lastApplied);
        }

        void restore() {
            if (LAST_APPLIED != null) {
                try {
                    LAST_APPLIED.set(null, lastApplied);
                } catch (ReflectiveOperationException e) {
                    // ignore
                }
            }
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (enabled) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
        }
    }
}
