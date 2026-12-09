package com.y271727uy.FRMC.integration.vulkanmod;

import net.minecraftforge.fml.loading.FMLLoader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 当前启动是否运行在 VulkanMod（VulkanForge）的 Vulkan 后端上。
 *
 * <p>VulkanForge 在任何 mixin 应用之前就确定本次启动的后端（{@code net.vulkanmod.backend.BackendSelection}），
 * 启动期间不会切换，所以 mixin 插件阶段即可查询。没装 vulkanmod 或处于 OpenGL 模式时返回 false。
 * 通过反射调用，FRMC 不对 vulkanmod 产生硬依赖。
 */
public final class VulkanBackend {
    private static final Logger LOGGER = LogManager.getLogger("FRMC");
    private static final String MOD_ID = "vulkanmod";
    private static final String BACKEND_SELECTION = "net.vulkanmod.backend.BackendSelection";

    private static volatile Boolean vulkan;

    private VulkanBackend() {
    }

    public static boolean isVulkan() {
        Boolean cached = vulkan;
        if (cached == null) {
            synchronized (VulkanBackend.class) {
                cached = vulkan;
                if (cached == null) {
                    cached = resolve();
                    vulkan = cached;
                }
            }
        }
        return cached;
    }

    private static boolean resolve() {
        try {
            if (FMLLoader.getLoadingModList().getModFileById(MOD_ID) == null) {
                return false;
            }
        } catch (Throwable ignored) {
            return false;
        }
        try {
            Class<?> selection = Class.forName(BACKEND_SELECTION, true, VulkanBackend.class.getClassLoader());
            boolean result = (Boolean) selection.getMethod("isVulkan").invoke(null);
            LOGGER.info("VulkanMod detected, rendering backend: {}", result ? "vulkan" : "opengl");
            return result;
        } catch (Throwable throwable) {
            LOGGER.error("VulkanMod is installed but its backend could not be queried; assuming OpenGL", throwable);
            return false;
        }
    }
}
