package com.y271727uy.FRMC;

import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.client.modelgap.ModelGapFixConfig;
import com.y271727uy.FRMC.integration.citadel.render.embeddium.CitadelEmbeddiumConfig;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.y271727uy.FRMC.client.FRMCClientSetup;
import com.y271727uy.FRMC.integration.manors_bounty.ManorsBountyIntegration;
import com.y271727uy.FRMC.integration.mooncakedelight.MooncakeDelightCroptopiaIntegration;
import com.y271727uy.FRMC.integration.vinery.VineryGrapejuiceTooltip;
import com.y271727uy.FRMC.integration.kaleidoscopetavern.TavernBarrelWine;
import com.y271727uy.FRMC.capability.displaywine.DisplayWinePlacementHandler;
import com.y271727uy.FRMC.integration.farm_and_charm.FeedingTroughInteractionHandler;
import com.y271727uy.FRMC.config.Config;
import com.y271727uy.FRMC.capability.entity.manager.entityactivity.EntityActivityManager;
import com.y271727uy.FRMC.config.EntityActivityConfig;
import com.y271727uy.FRMC.config.MobSpawnRateConfig;
import com.y271727uy.FRMC.config.SmoothBootConfig;
import com.y271727uy.FRMC.network.EntityActivityNetwork;
import com.y271727uy.FRMC.config.OnlineMusicConfig;
import com.y271727uy.FRMC.config.FRMCConfigPaths;
import com.y271727uy.FRMC.config.BlockCheckingConfig;
import com.y271727uy.FRMC.config.VillagerOptimizationConfig;
import com.y271727uy.FRMC.config.EntityRenderDiagnosticsConfig;
import com.y271727uy.FRMC.config.UntamedWildsAnimationConfig;
import com.y271727uy.FRMC.integration.untamedwilds.UntamedWildsFriendlyFireHandler;
import com.y271727uy.FRMC.integration.untamedwilds.UntamedWildsFriendlyFireConfig;
import com.y271727uy.FRMC.capability.guidance.AiGuidanceLogInjector;
import com.y271727uy.FRMC.capability.blockchecking.server.BlockCheckingCommands;
import com.y271727uy.FRMC.capability.blockchecking.server.BlockCheckingRuntime;
import com.y271727uy.FRMC.capability.villager.diagnostics.VillagerProfiler;
import com.y271727uy.FRMC.capability.villager.diagnostics.VillagerProfilerCommands;
import com.y271727uy.FRMC.capability.data_group.DataGroupInit;
import com.y271727uy.FRMC.network.BlockCheckingNetwork;
import com.y271727uy.FRMC.integration.ftbquests.FtbQuestsIntegration;
import com.y271727uy.FRMC.integration.terrablender.AreaCacheDiagnostics;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
// import com.y271727uy.FRMC.prefab.PrefabStructureCommands;
// import com.y271727uy.FRMC.prefab.PrefabBlueprintInteractionHandler;
// import com.y271727uy.FRMC.prefab.PrefabStructureReloadListener;
// import com.y271727uy.FRMC.prefab.PrefabStructureNetwork;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

@Mod(FRMCMod.MODID)
@SuppressWarnings("removal")
public class FRMCMod {
    public static final String MODID = "frmc";
    private static final Logger LOGGER = LogUtils.getLogger();

    public FRMCMod() {
        logForgeTurboReports();
        FRMCConfigPaths.ensureDirectory();
        AiGuidanceLogInjector.injectOnce();
        FRMCConfigPaths.ensureMusicListFile();
        FRMCConfigPaths.migrateLegacy("frmc-online-music.toml");
        FRMCConfigPaths.migrateLegacy("frmc-model-gap-fix.toml");
        FRMCConfigPaths.migrateLegacy("frmc-entity-activity.properties");
        FRMCConfigPaths.migrateLegacy("frmc-mob-spawn-rate.properties");
        FRMCConfigPaths.migrateLegacy("frmc-recipe-search.properties");
        FRMCConfigPaths.migrateLegacy("frmc-blockchecking.properties");
        FRMCConfigPaths.migrateLegacy("frmc-mixin-blacklist.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, OnlineMusicConfig.SPEC, "frmc/frmc-online-music.toml");
        SmoothBootConfig smoothBootConfig = SmoothBootConfig.load();
        System.setProperty("frmc.smoothboot.bootstrapThreads", Integer.toString(smoothBootConfig.threadCount.bootstrap));
        System.setProperty("frmc.smoothboot.mainThreads", Integer.toString(smoothBootConfig.threadCount.main));
        System.setProperty("frmc.smoothboot.gamePriority", Integer.toString(smoothBootConfig.threadPriority.game));
        System.setProperty("frmc.smoothboot.integratedServerPriority", Integer.toString(smoothBootConfig.threadPriority.integratedServer));
        System.setProperty("frmc.smoothboot.bootstrapPriority", Integer.toString(smoothBootConfig.threadPriority.bootstrap));
        System.setProperty("frmc.smoothboot.mainPriority", Integer.toString(smoothBootConfig.threadPriority.main));
        System.setProperty("frmc.smoothboot.ioPriority", Integer.toString(smoothBootConfig.threadPriority.io));
        System.setProperty("frmc.smoothboot.modLoading", Integer.toString(smoothBootConfig.threadPriority.modLoading));
        ModelGapFixConfig.register();
        com.y271727uy.FRMC.integration.xaero.XaeroPerformanceConfig.register();
        CitadelEmbeddiumConfig.register();
        EmbeddiumPortConfig.register();
        UntamedWildsFriendlyFireConfig.register();
        UntamedWildsAnimationConfig.register();
        com.y271727uy.FRMC.integration.vitalherbs.VitalHerbsRenderConfig.register();
        com.y271727uy.FRMC.integration.stellarview.StellarViewRenderConfig.register();
        com.y271727uy.FRMC.capability.hud.HudFrameLimitConfig.register();
        EntityRenderDiagnosticsConfig.load();

        var modEventBus = MooncakeDelightCroptopiaIntegration.getModEventBus();
        modEventBus.addListener(FRMCMod::closeForgeTurboEventHook);
        AreaCacheDiagnostics.register(modEventBus);
        com.y271727uy.FRMC.integration.alexsmobs.CreeperPredatorTracker.register();
        com.y271727uy.FRMC.integration.alexsmobs.AlexsMobsLevelMapRelease.register();
        com.y271727uy.FRMC.integration.kubejs.KubeJSServerResourcesRelease.register();
        com.y271727uy.FRMC.integration.xaero.XaeroServerConfigRelease.register();
        com.y271727uy.FRMC.integration.sereneseasons.SereneSeasonsServerRelease.register();
        com.y271727uy.FRMC.integration.ftbquests.FtbQuestsServerRelease.register();
        com.y271727uy.FRMC.capability.leak.GhostPlayerSweeper.register();
        com.y271727uy.FRMC.capability.worldgen.BiomeLookupDiagnostics.register();
        com.y271727uy.FRMC.integration.jasione.JasioneSnapshotGuard.register(modEventBus);
        MooncakeDelightCroptopiaIntegration.registerListeners(modEventBus);
        ManorsBountyIntegration.register(modEventBus);
        MinecraftForge.EVENT_BUS.register(VineryGrapejuiceTooltip.class);
        if (ModList.get().isLoaded("kaleidoscope_tavern")) {
            MinecraftForge.EVENT_BUS.register(TavernBarrelWine.class);
        }
        MinecraftForge.EVENT_BUS.register(DisplayWinePlacementHandler.class);
        if (ModList.get().isLoaded("citadel")) {
            MinecraftForge.EVENT_BUS.register(com.y271727uy.FRMC.integration.citadel.tick.ServerLeakGuard.INSTANCE);
        }
        if (ModList.get().isLoaded("farm_and_charm")) {
            MinecraftForge.EVENT_BUS.register(FeedingTroughInteractionHandler.class);
        }
        EntityActivityNetwork.register();
        MinecraftForge.EVENT_BUS.register(EntityActivityNetwork.class);
        BlockCheckingNetwork.register();
        com.y271727uy.FRMC.integration.travelerstitles.StructureTitleNetwork.register();
        com.y271727uy.FRMC.capability.teammap.TeamMapNetwork.register();
        if (ModList.get().isLoaded("ftbteams")) {
            com.y271727uy.FRMC.integration.ftbteams.FtbTeamsTeamMapIntegration.register();
        }
        MinecraftForge.EVENT_BUS.register(com.y271727uy.FRMC.integration.travelerstitles.StructureTitleTracker.class);
        MinecraftForge.EVENT_BUS.register(BlockCheckingNetwork.class);
        EntityActivityConfig.load();
        MobSpawnRateConfig.load();
        BlockCheckingConfig.load();
        VillagerOptimizationConfig.load();
        MinecraftForge.EVENT_BUS.register(EntityActivityManager.class);
        MinecraftForge.EVENT_BUS.register(UntamedWildsFriendlyFireHandler.class);
        MinecraftForge.EVENT_BUS.register(BlockCheckingRuntime.class);
        MinecraftForge.EVENT_BUS.register(BlockCheckingCommands.class);
        MinecraftForge.EVENT_BUS.register(VillagerProfiler.class);
        MinecraftForge.EVENT_BUS.register(com.y271727uy.FRMC.capability.entity.manager.village.VillagerFreezeManager.class);
        MinecraftForge.EVENT_BUS.register(VillagerProfilerCommands.class);
        DataGroupInit.init();
        FtbQuestsIntegration.register();
        // MinecraftForge.EVENT_BUS.addListener(PrefabStructureReloadListener::onAddReloadListeners);
        // MinecraftForge.EVENT_BUS.addListener(PrefabStructureCommands::onRegisterCommands);
        // MinecraftForge.EVENT_BUS.addListener(PrefabStructureNetwork::onDatapackSync);
        // MinecraftForge.EVENT_BUS.addListener(PrefabBlueprintInteractionHandler::onRightClickBlock);
        // PrefabStructureNetwork.register();

        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> FRMCClientSetup.register(modEventBus));

        if (Config.recipeSearchEnabled) {
            LOGGER.info("Recipe search optimization enabled - using decision tree accelerated RecipeManagement");
        }

        if (Config.openglFrameProbeEnabled) {
            LOGGER.info("OpenGL frame probe enabled - logging frame stalls over {} ms and printing one-time context details", Config.openglStutterThresholdMs);
        }

        LOGGER.info("FRMC mod initialized");
    }

    /**
     * ForgeTurbo 的 javaagent 核心在 log4j 之外运行，晚于语言提供器阶段的统计（如建模块层时的 Jar.getPackages）
     * 以 forgeturbo.report.* 系统属性留下，这里写进日志后删除。
     */
    /**
     * mod 加载完成：关闭 ForgeTurbo 的事件监听器快速路径（之后零星的注册走 Forge 原逻辑），并把统计写进日志。
     * 钩子约定：以 (null, null) 调用即关闭并返回统计字符串。
     */
    private static void closeForgeTurboEventHook(net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent event) {
        try {
            Object hook = System.getProperties().get("forgeturbo.hook.eventbus.createWrapper");
            if (hook instanceof java.util.function.BiFunction<?, ?, ?> function) {
                @SuppressWarnings("unchecked")
                Object report = ((java.util.function.BiFunction<Object, Object, Object>) function).apply(null, null);
                LOGGER.info("[ForgeTurbo] {}", report);
            }
        } catch (Throwable ignored) {
            // 统计而已
        }
    }

    private static void logForgeTurboReports() {
        try {
            for (String key : System.getProperties().stringPropertyNames()) {
                if (key.startsWith("forgeturbo.report.")) {
                    LOGGER.info("[ForgeTurbo] {}", System.getProperty(key));
                    System.clearProperty(key);
                }
            }
        } catch (Throwable ignored) {
            // 统计而已
        }
    }
}
