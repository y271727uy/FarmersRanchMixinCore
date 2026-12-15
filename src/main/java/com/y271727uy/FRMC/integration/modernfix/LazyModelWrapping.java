package com.y271727uy.FRMC.integration.modernfix;

import org.embeddedt.modernfix.ModernFixClient;
import org.embeddedt.modernfix.api.entrypoint.ModernFixClientIntegration;

import java.util.Map;

/**
 * 把 {@code ModelEvent.ModifyBakingResult} 里"对整张表逐个包装"的做法改到 ModernFix 的逐模型烘焙回调里。
 * <p>
 * ModernFix 动态资源下，事件里的 {@code get(key)} 会当场烘焙模型，再 {@code put} 回去成了常驻覆盖：
 * 启动时要把这些模型全部烘焙一遍。改成在 ModernFix 烘焙顶层模型时包装后，只在真正用到时烘焙。
 * <p>
 * 只有事件表是 ModernFix 的动态表时才走这条路；否则（没有 ModernFix 或关了动态资源）照原逻辑在事件里包装。
 * 集成在事件时才注册，所以排在 Constancy 的集成之后，嵌套顺序与原来相同（Constancy 在内，这里的包装在外）。
 */
public final class LazyModelWrapping {
    private static final String MODERNFIX_PACKAGE = "org.embeddedt.modernfix.";

    private LazyModelWrapping() {
    }

    /** 事件表是否为 ModernFix 动态资源的模拟表；是则 ModernFix 一定已加载。 */
    public static boolean isDynamicModelMap(Map<?, ?> models) {
        return models != null && models.getClass().getName().startsWith(MODERNFIX_PACKAGE);
    }

    /** 只在 {@link #isDynamicModelMap} 为 true 后调用（否则 ModernFix 的类可能不存在）。 */
    public static void register(Object integration) {
        ModernFixClientIntegration typed = (ModernFixClientIntegration) integration;
        synchronized (ModernFixClient.CLIENT_INTEGRATIONS) {
            if (!ModernFixClient.CLIENT_INTEGRATIONS.contains(typed)) {
                ModernFixClient.CLIENT_INTEGRATIONS.add(typed);
            }
        }
    }
}
