package com.y271727uy.FRMC.integration.stellarview;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;
import org.slf4j.Logger;

import it.unimi.dsi.fastutil.ints.IntArrayList;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Stellar View 天空开销诊断（{@code sky_diagnostics = true} 时启用）。每 10 秒往日志写一行，按部分拆开：
 * <ul>
 *   <li>CPU：渲染线程在该部分花的时间（含驱动提交）；</li>
 *   <li>GPU：用 {@code GL_TIMESTAMP} 查询测的显卡执行时间（结果在几帧后异步读取，不会让 CPU 等显卡）；</li>
 *   <li>星星/尘埃实例数、实例化绘制次数、平均俯仰角（抬头为负）。</li>
 * </ul>
 * 用来判断天空慢在"显卡要处理的顶点/像素太多"（GPU 高，视锥剔除有用）还是"提交/驱动开销"（CPU 高、GPU 低）。
 * 不引用 Stellar View 类型；只在渲染线程使用。
 */
public final class SkyDiagnostics {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long INTERVAL_NANOS = 10_000_000_000L;

    public static final int SKY = 0;
    public static final int STARS = 1;
    public static final int DUST = 2;
    public static final int TEXTURED = 3;
    private static final String[] NAMES = {"sky", "stars", "dust", "textured"};
    private static final int CATEGORIES = NAMES.length;

    private static boolean frameActive;
    private static final long[] cpuStart = new long[CATEGORIES];
    private static final long[] cpuNanos = new long[CATEGORIES];
    private static final long[] gpuNanos = new long[CATEGORIES];
    private static int gpuFrames;
    private static int frames;
    private static long starInstances;
    private static long dustInstances;
    private static long drawnStarInstances;
    private static boolean verifyPending;
    private static int instancedDraws;
    private static double pitchSum;
    private static int current = -1;
    private static long windowStart;

    private static Boolean timerSupported;
    private static final IntArrayList FREE_QUERIES = new IntArrayList();
    /** 每帧一组：{类别, 开始查询, 结束查询, ...}。 */
    private static final Deque<int[]> PENDING = new ArrayDeque<>();
    private static final IntArrayList FRAME_QUERIES = new IntArrayList();
    /** 当前帧每次星星实例化绘制的实例数，报告时输出最后一帧的分布。 */
    private static final IntArrayList FRAME_DRAWS = new IntArrayList();
    private static int[] lastFrameDraws = new int[0];
    private static int skyStartQuery;
    private static int partStartQuery;

    private SkyDiagnostics() {
    }

    private static boolean enabled() {
        return StellarViewRenderConfig.skyDiagnostics();
    }

    public static void beginSky() {
        frameActive = enabled();
        if (!frameActive) {
            return;
        }
        if (timerSupported == null) {
            timerSupported = GL.getCapabilities().OpenGL33 || GL.getCapabilities().GL_ARB_timer_query;
            LOGGER.info("Stellar View sky diagnostics enabled (GPU timer queries: {})", timerSupported);
        }
        FRAME_QUERIES.clear();
        FRAME_DRAWS.clear();
        cpuStart[SKY] = System.nanoTime();
        if (timerSupported) {
            skyStartQuery = timestamp();
        }
    }

    public static void endSky() {
        if (!frameActive) {
            return;
        }
        cpuNanos[SKY] += System.nanoTime() - cpuStart[SKY];
        if (timerSupported) {
            FRAME_QUERIES.add(SKY);
            FRAME_QUERIES.add(skyStartQuery);
            FRAME_QUERIES.add(timestamp());
            PENDING.addLast(FRAME_QUERIES.toIntArray());
        }
        if (current > SKY) {
            // 部分没有正常结束（异常），丢弃它的开始查询。
            if (timerSupported) {
                FREE_QUERIES.add(partStartQuery);
            }
            current = -1;
        }
        lastFrameDraws = FRAME_DRAWS.toIntArray();
        verifyPending = false;
        frameActive = false;
        frames++;
        pitchSum += Minecraft.getInstance().gameRenderer.getMainCamera().getXRot();
        collectGpuResults();
        long now = System.nanoTime();
        if (windowStart == 0L) {
            windowStart = now;
        } else if (now - windowStart >= INTERVAL_NANOS) {
            report();
            windowStart = now;
            verifyPending = true;
        }
    }

    /** 进入天空里的某个部分（星星/尘埃/贴图天体）。部分之间不嵌套；已在别的部分里时忽略。 */
    public static void begin(int category) {
        if (!frameActive || current > SKY) {
            return;
        }
        if (category == STARS || category == DUST) {
            // 攒着的贴图天体本来会在星星/尘埃 bind 前画掉；提前到这里画，免得算进星星的时间。顺序不变。
            SkyBatchState.flushIfPending();
        }
        current = category;
        cpuStart[category] = System.nanoTime();
        if (timerSupported) {
            partStartQuery = timestamp();
        }
    }

    public static void end(int category) {
        if (!frameActive || current != category) {
            return;
        }
        current = -1;
        cpuNanos[category] += System.nanoTime() - cpuStart[category];
        if (timerSupported) {
            FRAME_QUERIES.add(category);
            FRAME_QUERIES.add(partStartQuery);
            FRAME_QUERIES.add(timestamp());
        }
    }

    /** 星星/尘埃的实例化绘制（{@code CelestialInstancedBuffer.drawWithShader}）。 */
    public static void instancedDraw(int instances) {
        if (!frameActive) {
            return;
        }
        instancedDraws++;
        if (current == DUST) {
            dustInstances += instances;
        } else {
            starInstances += instances;
            FRAME_DRAWS.add(instances);
        }
    }

    /** 每个统计周期请求一帧剔除自检。 */
    static boolean verifyRequested() {
        return frameActive && verifyPending;
    }

    /** 剔除后实际提交的实例数（星星；尘埃云按全部计）。 */
    public static void drawnInstances(int drawn) {
        if (frameActive && current != DUST) {
            drawnStarInstances += drawn;
        }
    }

    private static int timestamp() {
        int id = FREE_QUERIES.isEmpty() ? GL15C.glGenQueries() : FREE_QUERIES.removeInt(FREE_QUERIES.size() - 1);
        GL33C.glQueryCounter(id, GL33C.GL_TIMESTAMP);
        return id;
    }

    private static void collectGpuResults() {
        while (!PENDING.isEmpty()) {
            int[] record = PENDING.peekFirst();
            int lastQuery = record[record.length - 1];
            if (GL15C.glGetQueryObjecti(lastQuery, GL15C.GL_QUERY_RESULT_AVAILABLE) == 0) {
                if (PENDING.size() > 8) {
                    // 结果迟迟不可用就丢弃，避免队列无限增长。
                    PENDING.pollFirst();
                    release(record);
                    continue;
                }
                return;
            }
            PENDING.pollFirst();
            for (int i = 0; i < record.length; i += 3) {
                long start = GL33C.glGetQueryObjectui64(record[i + 1], GL15C.GL_QUERY_RESULT);
                long end = GL33C.glGetQueryObjectui64(record[i + 2], GL15C.GL_QUERY_RESULT);
                gpuNanos[record[i]] += Math.max(0L, end - start);
            }
            gpuFrames++;
            release(record);
        }
    }

    private static void release(int[] record) {
        for (int i = 0; i < record.length; i += 3) {
            FREE_QUERIES.add(record[i + 1]);
            FREE_QUERIES.add(record[i + 2]);
        }
    }

    private static void report() {
        StringBuilder line = new StringBuilder("Stellar View sky diagnostics: frames=").append(frames)
                .append(" pitch=").append(String.format("%.0f", pitchSum / Math.max(1, frames)))
                .append(" batching=").append(SkyBatchState.shader != null && StellarViewRenderConfig.batchSkyObjects());
        for (int i = 0; i < CATEGORIES; i++) {
            line.append(' ').append(NAMES[i]).append("[cpu=").append(cpuNanos[i] / 1000L / Math.max(1, frames))
                    .append("us gpu=").append(gpuFrames == 0 ? "?" : gpuNanos[i] / 1000L / gpuFrames + "us").append(']');
        }
        line.append(" starInstances=").append(starInstances / Math.max(1, frames))
                .append(" drawnStarInstances=").append(drawnStarInstances / Math.max(1, frames))
                .append(" dustInstances=").append(dustInstances / Math.max(1, frames))
                .append(" instancedDraws=").append(String.format("%.1f", (double) instancedDraws / Math.max(1, frames)));
        long[] verification = StarCulling.takeVerification();
        line.append(" cullCheck=").append(verification[1]).append('/').append(verification[0]).append("_onscreen");
        int[] sorted = lastFrameDraws.clone();
        java.util.Arrays.sort(sorted);
        line.append(" starDraws(desc)=[");
        for (int i = sorted.length - 1; i >= 0; i--) {
            line.append(sorted[i]).append(i > 0 ? "," : "");
        }
        line.append(']');
        LOGGER.info(line.toString());
        java.util.Arrays.fill(cpuNanos, 0L);
        java.util.Arrays.fill(gpuNanos, 0L);
        gpuFrames = 0;
        frames = 0;
        starInstances = 0L;
        dustInstances = 0L;
        drawnStarInstances = 0L;
        instancedDraws = 0;
        pitchSum = 0.0;
    }
}
