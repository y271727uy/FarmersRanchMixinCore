package com.y271727uy.FRMC.integration.vulkanmod;

import java.util.List;
import java.util.Set;

public final class VulkanModeMixinGate {
    private static final String MIXIN_PACKAGE = "com.y271727uy.FRMC.mixin.";

    private static final Set<String> CLASSES = Set.of(
        MIXIN_PACKAGE + "minecraft.client.renderer.GameRendererHudFrameLimitMixin",
        MIXIN_PACKAGE + "minecraft.client.MinecraftHudCaptureTargetMixin",
        MIXIN_PACKAGE + "minecraft.platform.GlStateManagerHudCaptureBlendMixin",
        MIXIN_PACKAGE + "minecraft.client.opengl.MinecraftFrameProbeMixin",
        MIXIN_PACKAGE + "opengl.RenderSystemMixin",
        MIXIN_PACKAGE + "citadel.model.AdvancedModelBoxMixin",
        MIXIN_PACKAGE + "citadel.model.BasicModelPartMixin",
        MIXIN_PACKAGE + "minecraft.vertex.BufferUploaderSkyBatchFlushMixin",
        MIXIN_PACKAGE + "embeddium.perf.retro.ChunkRenderDispatcherIdleBuffersFixMixin",
        MIXIN_PACKAGE + "embeddium.perf.retro.GlStateManagerViewportMixin",
        MIXIN_PACKAGE + "embeddium.perf.retro.BufferBuilderQuadSortMixin",
        MIXIN_PACKAGE + "embeddium.perf.retro.RenderTargetFastBlitMixin"
    );

    private static final List<String> PREFIXES = List.of(
        MIXIN_PACKAGE + "oculus.",
        MIXIN_PACKAGE + "chloride.",
        MIXIN_PACKAGE + "acceleratedrendering.",
        MIXIN_PACKAGE + "mixinsquared.acceleratedrendering.",
        MIXIN_PACKAGE + "stellarview."
    );

    private VulkanModeMixinGate() {
    }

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
