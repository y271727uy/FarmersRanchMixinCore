package com.y271727uy.FRMC.integration.forgeturbo;

import com.mojang.logging.LogUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

import java.util.function.Supplier;

public final class ForgeTurboStartupHooks {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String CLASS_PRELOAD_STOP = "forgeturbo.hook.classPreload.stop";

    private ForgeTurboStartupHooks() {
    }

    public static void register() {
        if (FMLEnvironment.dist == Dist.DEDICATED_SERVER) {
            MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent event) -> startupFinished());
        }
    }

    public static void startupFinished() {
        try {
            if (System.getProperties().get("forgeturbo.hook.mixinTargetIndex") instanceof Runnable release) release.run();
        } catch (RuntimeException ex) {
            LOGGER.warn("Mixin index cleanup failed", ex);
        }
        try {
            if (System.getProperties().get("forgeturbo.hook.startupProfile") instanceof Runnable finish) finish.run();
        } catch (RuntimeException failure) {
            LOGGER.warn("Startup profile unavailable", failure);
        }
        try {
            if (System.getProperties().get("forgeturbo.hook.resourceIndex") instanceof Runnable release) release.run();
        } catch (RuntimeException ex) {
            LOGGER.warn("ForgeTurbo resource index cleanup failed", ex);
        }
        try {
            if (System.getProperties().get("forgeturbo.hook.fml.scanCache") instanceof Runnable finish) finish.run();
        } catch (RuntimeException ex) {
            LOGGER.warn("ForgeTurbo scanCache cleanup failed", ex);
        }
        try {
            Object hook = System.getProperties().get(CLASS_PRELOAD_STOP);
            if (hook instanceof Supplier<?> supplier) {
                LOGGER.info("[ForgeTurbo] {}", supplier.get());
            }
        } catch (Throwable ignored) {
        }
    }
}
