package com.y271727uy.FRMC.integration.vulkanmod;

import java.util.List;
import java.util.Set;

/**
 * Vulkan 后端下不加载的 FRMC mixin。OpenGL 模式（含装了 VulkanMod 但选了 OpenGL）照常加载。
 * 加载条件的入口仍在 {@code FRMCMixinLoadConfig}，这里只维护名单。
 */
public final class VulkanModeMixinGate {
    private static final String MIXIN_PACKAGE = "com.y271727uy.FRMC.mixin.";

    /**
     * 与 Vulkan 渲染路径冲突的原版钩子：VulkanMod 重写了 GlStateManager 混合函数、主渲染目标与
     * runTick 里的 blitToScreen（@Redirect），HUD 帧缓存和 OpenGL 帧探针在 Vulkan 下语义不成立。
     */
    private static final Set<String> CLASSES = Set.of(
        MIXIN_PACKAGE + "minecraft.client.renderer.GameRendererHudFrameLimitMixin",
        MIXIN_PACKAGE + "minecraft.client.MinecraftHudCaptureTargetMixin",
        MIXIN_PACKAGE + "minecraft.platform.GlStateManagerHudCaptureBlendMixin",
        MIXIN_PACKAGE + "minecraft.client.opengl.MinecraftFrameProbeMixin",
        MIXIN_PACKAGE + "opengl.RenderSystemMixin",
        // Citadel 快速路径在任何判断之前就把 VertexConsumer 强转成 AR 的 IAcceleratedVertexConsumer；
        // Vulkan 下 AR 的 mixin 被取消，BufferBuilder 不再实现它，进世界渲染 Citadel 生物即 ClassCastException。
        MIXIN_PACKAGE + "citadel.model.AdvancedModelBoxMixin",
        MIXIN_PACKAGE + "citadel.model.BasicModelPartMixin",
        // Stellar View 天体合批的刷新钩子；合批在 Vulkan 下整体关闭（见 PREFIXES 的 stellarview.）。
        MIXIN_PACKAGE + "minecraft.vertex.BufferUploaderSkyBatchFlushMixin"
    );

    /**
     * 目标模组的 mixin 在 Vulkan 下会被 VulkanForge 的 OpenGlOnlyMixinGate 取消
     * （Oculus、Chloride、Accelerated Rendering），FRMC 挂在它们上面的钩子随之失效，一起不加载。
     */
    private static final List<String> PREFIXES = List.of(
        MIXIN_PACKAGE + "oculus.",
        MIXIN_PACKAGE + "chloride.",
        MIXIN_PACKAGE + "acceleratedrendering.",
        MIXIN_PACKAGE + "mixinsquared.acceleratedrendering.",
        // Stellar View 优化（天体合批、星星裁剪、诊断）在 Vulkan 下星星渲染异常（黑芯方块），
        // 整体不加载，交给 Stellar View 原版路径。
        MIXIN_PACKAGE + "stellarview."
    );

    private VulkanModeMixinGate() {
    }

    /** 该 mixin 在本次启动是否因 Vulkan 后端而跳过。 */
    public static boolean isBlocked(String mixinClassName) {
        if (!isListed(mixinClassName)) {
            return false;
        }
        return VulkanBackend.isVulkan();
    }

    private static boolean isListed(String mixinClassName) {
        if (CLASSES.contains(mixinClassName)) {
            return true;
        }
        for (String prefix : PREFIXES) {
            if (mixinClassName.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
