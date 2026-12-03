package com.y271727uy.FRMC.bootstrap;

import com.y271727uy.FRMC.mixin.blacklist.application.FRMCMixinBlacklistApplication;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.transformer.Config;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * FastChunkGen（0.34 和 0.40 同名）的 {@code deadlocks.MixinDataFixerType} 和 FRMC 的 {@code fastchunkgen.TypeMixin}
 * 都 {@code @Redirect} DFU {@code Type.rewrite} 里的同一个 {@code CompletableFuture.join()}。
 *
 * <p>两个都织入时，优先级高的 FRMC 先占住调用点，FastChunkGen 那个被跳过；它的配置是 {@code defaultRequire: 1}，
 * 于是抛 "Critical injection failure"，整个 {@code Type} 变换失败、退回原始字节码，两边的重定向都没生效。
 *
 * <p>不能用 MixinSquared 的 canceller 或 FRMC 黑名单：二者都是挂在 Forge 活动 transformer 上的 extension，
 * 而 {@code Type} 在 datafixerupper 模块里，是 MixinRuntime 用它自己的 transformer 变换的，那里没有这些 extension。
 * 所以在 FastChunkGen 的配置被 prepare 之前（FRMC 配置的 onLoad 早于它）直接从配置的 mixin 列表里删掉这一项，
 * 任何 transformer 读这份配置都看不到它。
 *
 * <p>只留 FRMC 的：FRMC 的版本不引用 mod 类，不依赖跨类加载器可见性；{@code future.get()} 在 JDK 17 里本身就经
 * {@code ForkJoinPool.managedBlock} 阻塞，与 {@code CFUtil.join} 防线程池饿死的效果相同。
 * FRMC 的 TypeMixin 被用户拉黑时不删，避免两边都没有。
 */
public final class FastChunkGenDfuMixinRemoval {
    private static final String FASTCHUNKGEN_CONFIG = "fastchunkgen-fixes-worldgen-threading-issues.mixins.json";
    private static final String FASTCHUNKGEN_DFU_MIXIN = "deadlocks.MixinDataFixerType";
    private static final String FRMC_DFU_MIXIN = "com.y271727uy.FRMC.mixin.fastchunkgen.TypeMixin";

    private FastChunkGenDfuMixinRemoval() {
    }

    public static void apply() {
        if (!FRMCMixinBlacklistApplication.shouldApplyMixin(FRMC_DFU_MIXIN)) {
            return;
        }
        for (Config config : Mixins.getConfigs()) {
            if (!FASTCHUNKGEN_CONFIG.equals(config.getName())) {
                continue;
            }
            IMixinConfig mixinConfig = config.getConfig();
            try {
                Field field = mixinConfig.getClass().getDeclaredField("mixinClasses");
                field.setAccessible(true);
                @SuppressWarnings("unchecked")
                List<String> mixins = (List<String>) field.get(mixinConfig);
                if (mixins != null && mixins.contains(FASTCHUNKGEN_DFU_MIXIN)) {
                    // Gson 给的列表不一定可改，换成新列表。
                    List<String> filtered = new ArrayList<>(mixins);
                    filtered.remove(FASTCHUNKGEN_DFU_MIXIN);
                    field.set(mixinConfig, filtered);
                    System.out.println("[FRMC] Removed " + FASTCHUNKGEN_DFU_MIXIN + " from " + FASTCHUNKGEN_CONFIG
                        + "; FRMC's fastchunkgen.TypeMixin handles Type.rewrite");
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                System.err.println("[FRMC] Could not remove FastChunkGen DFU mixin: " + e);
            }
        }
    }
}
