package com.y271727uy.FRMC.integration.stellarview;

import net.minecraft.client.renderer.ShaderInstance;

/**
 * Stellar View 合批的共享状态。这个类不引用任何 Stellar View 类型，所以原版类上的 mixin（例如
 * {@code BufferUploader}）可以放心调用它，即使没装 Stellar View 也不会加载到它的类。
 */
public final class SkyBatchState {
    /** 当前是否处在 {@code ViewCenter.renderSky} 里并且允许合批。只在渲染线程读写。 */
    static boolean active;
    /** 合批缓冲里是否有还没画出去的四边形。 */
    static boolean pending;
    /** 正在执行 flush，防止 flush 自己调用 BufferUploader 时再次触发 flush。 */
    static boolean flushing;
    /** FRMC 注册的合批着色器；注册失败时为 null，此时不合批。 */
    static ShaderInstance shader;
    /** 由 {@link SkyObjectBatcher} 在类加载时填入，避免这里引用 Stellar View 类型。 */
    static Runnable flusher;

    private SkyBatchState() {
    }

    /** 其他绘制即将发生时调用：先把攒着的四边形画掉，保持原来的先后顺序。 */
    public static void flushIfPending() {
        if (pending && !flushing && flusher != null) {
            flusher.run();
        }
    }
}
