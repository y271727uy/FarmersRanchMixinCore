package com.y271727uy.FRMC.integration.stellarview;

import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.integration.oculus.OculusIntegration;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL42C;
import org.slf4j.Logger;

/**
 * Stellar View 星星的视锥剔除。
 *
 * <p>Stellar View 把一个星场（一级细节）的全部星星放进一个实例缓冲，每帧一次实例化绘制全部提交；屏幕外的星星照样
 * 要在显卡上跑完整的顶点着色器（几次 atan/sin/cos）。这里在上传时把实例按"从观察点看去的方向"分进立方体面上的
 * 若干格，每格连续存放，记下每格的方向锥（轴、半角）、最近距离和最大星星尺寸；绘制时只画方向锥与视锥相交的格，
 * 用 {@code glDrawElementsInstancedBaseInstance} 按范围提交。
 *
 * <p>正确性：
 * <ul>
 *   <li>星星方向的算法与 Stellar View 着色器完全一致（{@code StarPos - RelativeSpaceLy - RelativeSpaceKm.z / KM_PER_LY}，
 *       着色器三个分量都用 km.z，这里照抄）。</li>
 *   <li>观察点相对上传时移动了 δ 时，每颗星的方向最多偏转 asin(δ / 最近距离)，方向锥按此放大；δ 达到最近距离的一半
 *       时该格始终绘制。</li>
 *   <li>星星四边形相对方向点的偏移不超过 √2 × 尺寸，判断时按更宽的余量算。</li>
 *   <li>引力透镜开启（{@code LensingIntensity > 1}）时方向会被扭曲，此时不剔除。</li>
 * </ul>
 * 唯一的可见差别：同一缓冲内星星的提交顺序按方向重排了，两颗星恰好重叠时透明混合的先后会不同（星星只有几个像素）。
 *
 * <p>不引用 Stellar View 类型；只在渲染线程使用。
 */
public final class StarCulling {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final float KM_PER_LY = 9460730472581.2f;
    private static final float DEFAULT_DISTANCE = 100.0f;
    private static final float MIN_STAR_SIZE = 0.02f;
    /** 实例布局（与 {@code CelestialInstancedBuffer} 相同）：pos(3) color(4) rotation(1) size(1) maxDistance(1)。 */
    private static final int STRIDE = 10;
    private static final int SIZE_OFFSET = 8;
    /** 星星太少时分块不划算（每多一次绘制都有驱动开销）。 */
    private static final int MIN_INSTANCES = 2048;
    /** 每个缓冲最多提交几次绘制；可见段更多时合并间隔最小的相邻段。 */
    private static final int MAX_RUNS = 4;
    /** 可见实例超过这个比例时直接一次画完。 */
    private static final float FULL_DRAW_FRACTION = 0.75f;
    private static final int[] RUN_START = new int[512];
    private static final int[] RUN_END = new int[512];
    private static final int[] PLANES = {
            Matrix4f.PLANE_NX, Matrix4f.PLANE_PX, Matrix4f.PLANE_NY, Matrix4f.PLANE_PY
    };

    private static Boolean baseInstanceSupported;
    /** 正在上传/绘制的是星星（而非尘埃云）缓冲时的观察点；null 表示不在星星绘制里。 */
    private static Vector3f starLodReference;
    private static final Vector4f[] PLANE_CACHE = {new Vector4f(), new Vector4f(), new Vector4f(), new Vector4f()};
    private static final Matrix4f MVP = new Matrix4f();
    /** 自检结果（诊断用）：检查过的被剔除星星数、其中落在屏幕内的数量。 */
    private static long verifiedCulled;
    private static long verifyViolations;

    private StarCulling() {
    }

    /** 进入 {@code StarData.LOD.renderInstancedStarBuffer}；参数是 {@code SpaceCoords} 换算出的观察点（与着色器一致）。 */
    public static void enterStarLod(float lyX, float lyY, float lyZ, float kmZ) {
        if (starLodReference == null) {
            starLodReference = new Vector3f();
        }
        float km = kmZ / KM_PER_LY;
        starLodReference.set(lyX + km, lyY + km, lyZ + km);
    }

    public static void exitStarLod() {
        starLodReference = null;
    }

    private static boolean supported() {
        if (baseInstanceSupported == null) {
            baseInstanceSupported = GL.getCapabilities().OpenGL42;
            if (!baseInstanceSupported) {
                LOGGER.info("Stellar View star culling unavailable: OpenGL 4.2 (base instance) not supported");
            }
        }
        return baseInstanceSupported;
    }

    private static boolean active() {
        return StellarViewRenderConfig.cullOffscreenStars() && supported() && !OculusIntegration.isShaderPackInUse();
    }

    /**
     * 上传前调用：是星星缓冲且剔除开启时，就地重排 {@code instances} 并返回分块表；否则返回 null，数组不变。
     */
    public static Table prepareUpload(float[] instances) {
        if (starLodReference == null || !active() || instances.length / STRIDE < MIN_INSTANCES) {
            return null;
        }
        Table table = Table.build(instances, starLodReference);
        if (StellarViewRenderConfig.skyDiagnostics()) {
            // 自检需要星星位置；只在诊断开启时保留一份。
            table.positions = new float[table.total * 3];
            for (int i = 0; i < table.total; i++) {
                System.arraycopy(instances, i * STRIDE, table.positions, i * 3, 3);
            }
        }
        return table;
    }

    /** 诊断：取出并清零自检计数 {检查过的被剔除星星, 其中在屏幕内的}。 */
    public static long[] takeVerification() {
        long[] result = {verifiedCulled, verifyViolations};
        verifiedCulled = 0L;
        verifyViolations = 0L;
        return result;
    }

    /**
     * 代替 {@code glDrawElementsInstanced(GL_TRIANGLES, 6, GL_UNSIGNED_BYTE, 0, instances)}。
     *
     * @return 实际提交的实例数；返回 -1 表示没有处理，调用方应按原样绘制全部。
     */
    public static int draw(Table table, Matrix4f modelView, Matrix4f projection, Vector3f relativeLy, Vector3f relativeKm,
                           float lensingIntensity, int instances) {
        if (table == null || table.total != instances || lensingIntensity > 1.0f || !active()) {
            return -1;
        }
        float km = relativeKm.z / KM_PER_LY;
        float dx = relativeLy.x + km - table.refX;
        float dy = relativeLy.y + km - table.refY;
        float dz = relativeLy.z + km - table.refZ;
        float moved = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        projection.mul(modelView, MVP);
        for (int p = 0; p < PLANES.length; p++) {
            MVP.frustumPlane(PLANES[p], PLANE_CACHE[p]);
        }

        boolean verify = table.positions != null && SkyDiagnostics.verifyRequested();
        // 收集可见段 [start, end)。
        int runs = 0;
        int visibleInstances = 0;
        for (int c = 0; c < table.count.length; c++) {
            int count = table.count[c];
            if (count == 0) {
                continue;
            }
            int start = table.start[c];
            if (table.visible(c, moved)) {
                visibleInstances += count;
                if (runs > 0 && RUN_END[runs - 1] == start) {
                    RUN_END[runs - 1] = start + count;
                } else {
                    RUN_START[runs] = start;
                    RUN_END[runs] = start + count;
                    runs++;
                }
            } else if (verify) {
                verifyCell(table, c, relativeLy.x + km, relativeLy.y + km, relativeLy.z + km);
            }
        }
        if (visibleInstances > instances * FULL_DRAW_FRACTION) {
            return -1;
        }
        // 段太多：反复合并间隔最小的相邻段（多画一些被剔除的星星，换更少的绘制次数）。
        while (runs > MAX_RUNS) {
            int best = 0;
            int bestGap = Integer.MAX_VALUE;
            for (int r = 0; r + 1 < runs; r++) {
                int gap = RUN_START[r + 1] - RUN_END[r];
                if (gap < bestGap) {
                    bestGap = gap;
                    best = r;
                }
            }
            RUN_END[best] = RUN_END[best + 1];
            System.arraycopy(RUN_START, best + 2, RUN_START, best + 1, runs - best - 2);
            System.arraycopy(RUN_END, best + 2, RUN_END, best + 1, runs - best - 2);
            runs--;
        }
        int drawn = 0;
        for (int r = 0; r < runs; r++) {
            drawn += submit(RUN_START[r], RUN_END[r] - RUN_START[r]);
        }
        return drawn;
    }

    /** 用与着色器相同的算法把被剔除格里每颗星的中心投影到裁剪空间，落在屏幕内（含星星尺寸余量）就记一次违规。 */
    private static void verifyCell(Table table, int c, float viewX, float viewY, float viewZ) {
        Vector4f clip = new Vector4f();
        for (int i = table.start[c], end = i + table.count[c]; i < end; i++) {
            float x = table.positions[i * 3] - viewX;
            float y = table.positions[i * 3 + 1] - viewY;
            float z = table.positions[i * 3 + 2] - viewZ;
            float d = (float) Math.sqrt(x * x + y * y + z * z);
            if (!(d > 0.0f)) {
                continue;
            }
            float s = DEFAULT_DISTANCE / d;
            MVP.transform(clip.set(x * s, y * s, z * s, 1.0f));
            verifiedCulled++;
            // 允许 1% 的屏幕边缘余量：星星中心在屏幕外一点点时，四边形仍可能伸进屏幕，那由 margin 覆盖。
            float w = clip.w * 1.01f;
            if (clip.w > 0.0f && Math.abs(clip.x) <= w && Math.abs(clip.y) <= w) {
                verifyViolations++;
            }
        }
    }

    private static int submit(int start, int count) {
        if (start < 0 || count <= 0) {
            return 0;
        }
        GL42C.glDrawElementsInstancedBaseInstance(GL11C.GL_TRIANGLES, 6, GL11C.GL_UNSIGNED_BYTE, 0L, count, start);
        return count;
    }

    /** 一个星星缓冲的分块表。 */
    public static final class Table {
        final int total;
        final float refX;
        final float refY;
        final float refZ;
        final int[] start;
        final int[] count;
        final float[] axisX;
        final float[] axisY;
        final float[] axisZ;
        /** 方向锥半角（弧度）；≥ π 表示始终绘制。 */
        final float[] halfAngle;
        final float[] minDistance;
        final float[] maxSize;
        final float[] cosHalf;
        final float[] sinHalf;
        /** 仅诊断开启时保存（按重排后的顺序），供自检使用。 */
        float[] positions;

        private Table(int total, Vector3f reference, int cells) {
            this.total = total;
            this.refX = reference.x;
            this.refY = reference.y;
            this.refZ = reference.z;
            this.start = new int[cells];
            this.count = new int[cells];
            this.axisX = new float[cells];
            this.axisY = new float[cells];
            this.axisZ = new float[cells];
            this.halfAngle = new float[cells];
            this.minDistance = new float[cells];
            this.maxSize = new float[cells];
            this.cosHalf = new float[cells];
            this.sinHalf = new float[cells];
        }

        static Table build(float[] instances, Vector3f reference) {
            int n = instances.length / STRIDE;
            int grid = n >= 4096 ? 4 : n >= 1024 ? 3 : 2;
            int cells = 6 * grid * grid + 1;
            int always = cells - 1;
            Table table = new Table(n, reference, cells);

            int[] cellOf = new int[n];
            float[] ux = new float[n];
            float[] uy = new float[n];
            float[] uz = new float[n];
            float[] dist = new float[n];
            for (int i = 0; i < n; i++) {
                int o = i * STRIDE;
                float x = instances[o] - reference.x;
                float y = instances[o + 1] - reference.y;
                float z = instances[o + 2] - reference.z;
                float d = (float) Math.sqrt(x * x + y * y + z * z);
                dist[i] = d;
                if (!(d > 1.0e-6f) || !Float.isFinite(d)) {
                    cellOf[i] = always;
                    continue;
                }
                x /= d;
                y /= d;
                z /= d;
                ux[i] = x;
                uy[i] = y;
                uz[i] = z;
                cellOf[i] = cubeCell(x, y, z, grid);
            }

            // 计数排序，格内保持原顺序。
            int[] counts = table.count;
            for (int i = 0; i < n; i++) {
                counts[cellOf[i]]++;
            }
            int offset = 0;
            for (int c = 0; c < cells; c++) {
                table.start[c] = offset;
                offset += counts[c];
            }
            int[] cursor = table.start.clone();
            float[] sorted = new float[instances.length];
            float[] sumX = new float[cells];
            float[] sumY = new float[cells];
            float[] sumZ = new float[cells];
            java.util.Arrays.fill(table.minDistance, Float.MAX_VALUE);
            for (int i = 0; i < n; i++) {
                int c = cellOf[i];
                System.arraycopy(instances, i * STRIDE, sorted, cursor[c]++ * STRIDE, STRIDE);
                sumX[c] += ux[i];
                sumY[c] += uy[i];
                sumZ[c] += uz[i];
                table.minDistance[c] = Math.min(table.minDistance[c], dist[i]);
                table.maxSize[c] = Math.max(table.maxSize[c], instances[i * STRIDE + SIZE_OFFSET]);
            }
            System.arraycopy(sorted, 0, instances, 0, instances.length);

            for (int c = 0; c < cells; c++) {
                float len = (float) Math.sqrt(sumX[c] * sumX[c] + sumY[c] * sumY[c] + sumZ[c] * sumZ[c]);
                if (c == always || counts[c] == 0 || len < 1.0e-6f) {
                    table.halfAngle[c] = (float) Math.PI;
                    continue;
                }
                table.axisX[c] = sumX[c] / len;
                table.axisY[c] = sumY[c] / len;
                table.axisZ[c] = sumZ[c] / len;
            }
            float[] minCos = new float[cells];
            java.util.Arrays.fill(minCos, 1.0f);
            for (int i = 0; i < n; i++) {
                int c = cellOf[i];
                if (c == always) {
                    continue;
                }
                float dot = ux[i] * table.axisX[c] + uy[i] * table.axisY[c] + uz[i] * table.axisZ[c];
                minCos[c] = Math.min(minCos[c], dot);
            }
            for (int c = 0; c < cells; c++) {
                if (table.halfAngle[c] < Math.PI) {
                    // 加一点余量抵消浮点误差。
                    table.halfAngle[c] = (float) Math.acos(Math.max(-1.0f, Math.min(1.0f, minCos[c]))) + 1.0e-3f;
                }
                table.cosHalf[c] = (float) Math.cos(Math.min(Math.PI, table.halfAngle[c]));
                table.sinHalf[c] = (float) Math.sin(Math.min(Math.PI, table.halfAngle[c]));
            }
            return table;
        }

        /** 立方体贴图式分格：主轴决定面，另外两个分量投影后按 grid×grid 切分。 */
        private static int cubeCell(float x, float y, float z, int grid) {
            float ax = Math.abs(x);
            float ay = Math.abs(y);
            float az = Math.abs(z);
            int face;
            float s;
            float t;
            if (ax >= ay && ax >= az) {
                face = x > 0 ? 0 : 1;
                s = y / ax;
                t = z / ax;
            } else if (ay >= az) {
                face = y > 0 ? 2 : 3;
                s = x / ay;
                t = z / ay;
            } else {
                face = z > 0 ? 4 : 5;
                s = x / az;
                t = y / az;
            }
            int si = Math.min(grid - 1, Math.max(0, (int) ((s + 1.0f) * 0.5f * grid)));
            int ti = Math.min(grid - 1, Math.max(0, (int) ((t + 1.0f) * 0.5f * grid)));
            return (face * grid + si) * grid + ti;
        }

        boolean visible(int c, float moved) {
            float angle = halfAngle[c];
            if (angle >= Math.PI) {
                return true;
            }
            float cosA = cosHalf[c];
            float sinA = sinHalf[c];
            if (moved > 0.0f) {
                float nearest = minDistance[c];
                if (moved >= nearest * 0.5f) {
                    return true;
                }
                // 方向锥放大 asin(moved / nearest)：用和角公式更新 cos/sin，不调三角函数。
                float sinD = moved / nearest;
                float cosD = (float) Math.sqrt(1.0f - sinD * sinD);
                float c2 = cosA * cosD - sinA * sinD;
                sinA = sinA * cosD + cosA * sinD;
                cosA = c2;
                if (cosA <= 0.0f) {
                    // 放大后超过半球，始终绘制。
                    return true;
                }
            } else if (angle >= Math.PI * 0.5) {
                return true;
            }
            // 四边形相对方向点的偏移 ≤ √2 × 尺寸（尺寸只会被着色器缩小，下限 MIN_STAR_SIZE）。
            float margin = 1.5f * Math.max(maxSize[c], MIN_STAR_SIZE) + 0.5f;
            for (Vector4f plane : PLANE_CACHE) {
                float nx = plane.x;
                float ny = plane.y;
                float nz = plane.z;
                float nLength = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (nLength < 1.0e-6f) {
                    continue;
                }
                // 锥内方向与平面法线的最大点积：法线与轴夹角 α ≤ 半角时为 1，否则 cos(α - 半角)。
                float cosAlpha = Math.max(-1.0f, Math.min(1.0f, (nx * axisX[c] + ny * axisY[c] + nz * axisZ[c]) / nLength));
                float maxDot;
                if (cosAlpha >= cosA) {
                    maxDot = nLength;
                } else {
                    float sinAlpha = (float) Math.sqrt(1.0f - cosAlpha * cosAlpha);
                    maxDot = nLength * (cosAlpha * cosA + sinAlpha * sinA);
                }
                if (DEFAULT_DISTANCE * maxDot + plane.w + margin * nLength < 0.0f) {
                    return false;
                }
            }
            return true;
        }
    }
}
