package com.y271727uy.FRMC.config;

import com.y271727uy.FRMC.integration.vulkanmod.VulkanModeMixinGate;
import com.y271727uy.frmc.mixinfabricextras.MixinFabricExtras;
import java.util.List;
import java.util.function.Predicate;

import net.minecraftforge.fml.loading.FMLLoader;

public final class FRMCMixinLoadConfig {
    private static final String MIXIN_PACKAGE = "com.y271727uy.FRMC.mixin.";
    private static final List<String> BASE_MIXIN_PACKAGE_PREFIXES = List.of("minecraft.blockchecking.timing.");
    private static final String VIETNAM_WORM_MIXIN = "vietnam_delight.WormDropHandlerMixin";
    private static final String VIETNAM_WORM_TARGET = "net.mcreator.vietnamdelight.WormDropHandler";
    private static final String FASTCHUNKGEN_DFU_MIXIN = "fastchunkgen.TypeMixin";
    private static final String FASTCHUNKGEN_DFU_TARGET = "com.misanthropy.fastchunkgen.base.common.util.CFUtil";
    private static final String OCULUS_ENTITY_MIXIN = MIXIN_PACKAGE + "oculus.EmbeddiumEntityRenderMixin";
    private static final String EMBEDDIUM_GUI_MIXINS = "embeddium.gui.";
    private static final String EMBERBIUM_GUI_ANIMATION = "org.embeddedt.embeddium.gui.animation.Animation";
    private static final String EMBEDDIUM_FADE_MIXINS = "embeddium.fade.";
    private static final String EMBERBIUM_CHUNK_FADE_IN = "org.embeddedt.embeddium.render.chunk.ChunkFadeIn";
    private static final String EMBEDDIUM_PERF_MIXINS = "embeddium.perf.";
    private static final String EMBEDDIUM_GL_BUFFER_ARENA_MIXIN = "embeddium.perf.retro.GlBufferArenaCapacityMixin";
    private static final String EMBEDDIUM_GL_BUFFER_ARENA_TARGET = "me.jellysquid.mods.sodium.client.gl.arena.GlBufferArena";
    private static final String OCULUS_SHADOW_MIXINS = MIXIN_PACKAGE + "oculus.shadow.";
    private static final String OCULUS_PERF_MIXINS = "oculus.perf.";
    private static final String OCULUS_SHADOW_CULL_MIXINS = "oculus.perf.shadowcull.";
    private static final String OCULUS_FLYWHEEL_MIXINS = "oculus.flywheel.";
    private static final String EMBERLENS_PASS_TIMERS = "net.irisshaders.iris.pipeline.PassTimers";
    private static final String EMBERBIUM_RADIX_SORT = "me.jellysquid.mods.sodium.client.util.sorting.RadixSort";
    private static final String XAERO_MINIMAP_REFRESH_MIXIN = MIXIN_PACKAGE + "xaero.minimap.MinimapFboRefreshMixin";
    private static final List<String> XAERO_PERFORMANCE_MIXINS = List.of(
        MIXIN_PACKAGE + "xaero.worldmap.RegionTextureHeightArrayMixin",
        MIXIN_PACKAGE + "xaero.worldmap.RegionTextureUploadMixin",
        MIXIN_PACKAGE + "xaero.worldmap.MapLimiterPollingMixin",
        MIXIN_PACKAGE + "xaero.worldmap.MapWriterLayerMarksMixin",
        MIXIN_PACKAGE + "xaero.worldmap.TextureUploadBenchmarkMixin"
    );
    private static final String WORLDGEN_DIAGNOSTICS_MIXINS = MIXIN_PACKAGE + "minecraft.worldgen.diagnostics.";
    private static final String AR_GECKOLIB_MIXINS = MIXIN_PACKAGE + "acceleratedrendering.geckolib.";
    private static final String AR_MAID_MIXINS = MIXIN_PACKAGE + "acceleratedrendering.touhoulittlemaid.";

    private static final List<OptionalMixinIntegration> OPTIONAL_MIXIN_INTEGRATIONS = List.of(
        new OptionalMixinIntegration("touhoulittlemaid.", "touhou_little_maid"),
        new OptionalMixinIntegration("constancy.", "constancy", "modernfix"),
        new OptionalMixinIntegration("minecraft.recipe.deduplicator.farmersdelight.", "farmersdelight"),
        new OptionalMixinIntegration("alexscaves.", "alexscaves"),
        new OptionalMixinIntegration("minecraft.worldgen.locate.ParameterListMixin", "terrablender"),
        new OptionalMixinIntegration("alexscaves.MagneticOrbitVertexMixin", "alexscaves", "embeddium"),
        new OptionalMixinIntegration("alexsmobs.", "alexsmobs"),
        new OptionalMixinIntegration("aquaculture.", "aquaculture"),
        new OptionalMixinIntegration("architectury.", "architectury"),
        new OptionalMixinIntegration("oculus.flywheel.", "oculus", "embeddium", "flywheel"),
        new OptionalMixinIntegration("oculus.", "oculus", "embeddium"),
        new OptionalMixinIntegration("acceleratedrendering.render.RendererBoarLodMixin", "acceleratedrendering", "citadel", "untamedwilds"),
        new OptionalMixinIntegration("acceleratedrendering.render.LevelRendererCitadelMixin", "acceleratedrendering", "citadel"),
        new OptionalMixinIntegration("acceleratedrendering.render.LivingEntityRendererCitadelLodMixin", "acceleratedrendering", "citadel"),
        new OptionalMixinIntegration("acceleratedrendering.buffer.AcceleratedRingBuffersCitadelMixin", "acceleratedrendering", "citadel"),
        new OptionalMixinIntegration("acceleratedrendering.", "acceleratedrendering"),
        new OptionalMixinIntegration("almostunified.", "almostunified"),
        new OptionalMixinIntegration("betterfoliage.", "betterfoliage"),
        new OptionalMixinIntegration("braziliandelight.", "braziliandelight"),
        new OptionalMixinIntegration("blueprint.", "blueprint", "neapolitan", "regions_unexplored"),
        new OptionalMixinIntegration("chloride.", "chloride"),
        new OptionalMixinIntegration("embeddium.", "embeddium"),
        new OptionalMixinIntegration("citadel.model.Embeddium", "citadel", "embeddium"),
        new OptionalMixinIntegration("citadel.", "citadel"),
        new OptionalMixinIntegration("delighto_flight.", "delighto_flight"),
        new OptionalMixinIntegration("extradelight.", "extradelight"),
        new OptionalMixinIntegration("eggdelight.", "eggdelight"),
        new OptionalMixinIntegration("asyncparticles.", "asyncparticles", "fastchunkgen", "particlerain"),
        new OptionalMixinIntegration("fastchunkgen.", "fastchunkgen"),
        new OptionalMixinIntegration("farm_and_charm.", "farm_and_charm"),
        new OptionalMixinIntegration("farmersdelight.", "farmersdelight"),
        new OptionalMixinIntegration("farmersrespite.", "farmersrespite"),
        new OptionalMixinIntegration("farmersrespite.client.jei.", "farmersrespite", "jei"),
        new OptionalMixinIntegration("ftbquests.", "ftbquests"),
        new OptionalMixinIntegration("ftblibrary.", "ftblibrary"),
        new OptionalMixinIntegration("sophisticatedcore.", "sophisticatedcore"),
        new OptionalMixinIntegration("xaero.worldmap.SupportXaeroMinimapAccessor", "xaeroworldmap", "xaerominimap"),
        new OptionalMixinIntegration("foragersinsight.", "foragersinsight"),
        new OptionalMixinIntegration("forestry.", "forestry"),
        new OptionalMixinIntegration("fruits_delight.", "fruitsdelight"),
        new OptionalMixinIntegration("geckolib.", "geckolib"),
        new OptionalMixinIntegration("hearthandharvest.", "hearthandharvest"),
        new OptionalMixinIntegration("brewinandchewin.client.", "brewinandchewin", "jei"),
        new OptionalMixinIntegration("brewinandchewin.", "brewinandchewin"),
        new OptionalMixinIntegration("kaleidoscopecookery.", "kaleidoscope_cookery"),
        new OptionalMixinIntegration("kaleidoscopetavern.brewery.bac.", "kaleidoscope_tavern", "brewery", "brewinandchewin"),
        new OptionalMixinIntegration("alcocraftplus.", "alcocraftplus", "brewinandchewin"),
        new OptionalMixinIntegration("brewery.", "brewery", "brewinandchewin"),
        new OptionalMixinIntegration("yeastnfeast.", "yeastnfeast", "brewinandchewin"),
        new OptionalMixinIntegration("kaleidoscopetavern.brewery.", "kaleidoscope_tavern", "brewery"),
        new OptionalMixinIntegration("kaleidoscopetavern.vinery.", "kaleidoscope_tavern", "vinery"),
        new OptionalMixinIntegration("kaleidoscopetavern.client.BarrelRecipeCategoryMixin", "kaleidoscope_tavern", "jei"),
        new OptionalMixinIntegration("kaleidoscopetavern.client.ShakerRecipeCategoryMixin", "kaleidoscope_tavern", "jei"),
        new OptionalMixinIntegration("kaleidoscopetavern.", "kaleidoscope_tavern"),
        new OptionalMixinIntegration("dungeonsdelight.", "dungeonsdelight"),
        new OptionalMixinIntegration("kubejs.", "kubejs"),
        new OptionalMixinIntegration("manors_bounty.", "manors_bounty"),
        new OptionalMixinIntegration("manors_bounty_machine.", "manors_bounty_machine"),
        new OptionalMixinIntegration("modernui.", "modernui"),
        new OptionalMixinIntegration("mooncake_delight.", "mooncake_delight"),
        new OptionalMixinIntegration("mystiasizakaya.", "mystias_izakaya"),
        new OptionalMixinIntegration("nethervinery.", "nethervinery"),
        new OptionalMixinIntegration("nethers_exoticism.", "nethers_exoticism"),
        new OptionalMixinIntegration("oceanic_delight.", "oceanic_delight"),
        new OptionalMixinIntegration("overweight_farming.", "overweight_farming"),
        new OptionalMixinIntegration("ruok.particlerain.", "ruokmod", "particlerain"),
        new OptionalMixinIntegration("stardew_valley_food.", "sdvf"),
        new OptionalMixinIntegration("starlight.", "starlight"),
        new OptionalMixinIntegration("stellarview.", "stellarview"),
        new OptionalMixinIntegration("guideme.", "guideme"),
        new OptionalMixinIntegration("terrablender.", "terrablender"),
        new OptionalMixinIntegration("sereneseasons.", "sereneseasons"),
        new OptionalMixinIntegration("sinytra_connector.", "connectormod"),
        new OptionalMixinIntegration("thirst.", "thirst"),
        new OptionalMixinIntegration("untamed_wilds.", "untamedwilds"),
        new OptionalMixinIntegration("untamed_wilds.TerrestrialPathNavigationMixin", "untamedwilds", "citadel"),
        new OptionalMixinIntegration("unusualfishmod.", "unusualfishmod"),
        new OptionalMixinIntegration("vietnam_delight.cooking.", "vietnam_delight", "farmersdelight"),
        new OptionalMixinIntegration("vietnam_delight.", "vietnam_delight"),
        new OptionalMixinIntegration("vinery.", "vinery"),
        new OptionalMixinIntegration("vitalherbs.", "vital_herbs"),
        new OptionalMixinIntegration("xaero.minimap.", "xaerominimap"),
        new OptionalMixinIntegration("xaero.worldmap.", "xaeroworldmap"),
        new OptionalMixinIntegration("xaero.minimap.ftbteams.", "xaerominimap", "ftbteams"),
        new OptionalMixinIntegration("xaero.worldmap.ftbteams.", "xaeroworldmap", "ftbteams"),
        new OptionalMixinIntegration("ftbteams.", "ftbteams", "ftblibrary"),
        new OptionalMixinIntegration("youkaishomecoming.vinery.", "youkaishomecoming", "vinery"),
        new OptionalMixinIntegration("youkaishomecoming.", "youkaishomecoming")
    );

    private FRMCMixinLoadConfig() {
    }

    private static void initializeMixinFabricExtras() {
        try {
            MixinFabricExtras.init();
        } catch (Throwable ignored) {
        }
    }

    public static boolean isEnabled() {
        return isModLoaded("starlight") && isModLoaded("create");
    }

    public static boolean isIntegrationEnabled(String mixinClassName) {
        if (VulkanModeMixinGate.isBlocked(mixinClassName)) {
            return false;
        }
        if (XAERO_MINIMAP_REFRESH_MIXIN.equals(mixinClassName)) {
            return isModVersion("xaerominimap", "26.4.2")
                && isIntegrationEnabled(mixinClassName, FRMCMixinLoadConfig::isModLoaded);
        }
        if (XAERO_PERFORMANCE_MIXINS.contains(mixinClassName)) {
            return isModVersion("xaeroworldmap", "1.45.0")
                && isIntegrationEnabled(mixinClassName, FRMCMixinLoadConfig::isModLoaded);
        }
        if (OCULUS_ENTITY_MIXIN.equals(mixinClassName)) {
            return isModVersion("oculus", "1.8.0")
                && isModVersion("embeddium", "0.3.31+mc1.20.1")
                && !isModLoaded("bendylib");
        }
        if (mixinClassName.startsWith(WORLDGEN_DIAGNOSTICS_MIXINS)) {
            return WorldgenDiagnosticsSwitch.biomeLookupDiagnostics();
        }
        if (mixinClassName.startsWith(OCULUS_SHADOW_MIXINS)) {
            return isModVersion("oculus", "1.8.0")
                && isModLoaded("embeddium")
                && !isClassPresent(EMBERLENS_PASS_TIMERS);
        }
        return isIntegrationEnabled(mixinClassName, FRMCMixinLoadConfig::isModLoaded);
    }

    public static boolean isIntegrationEnabled(String mixinClassName, Predicate<String> modLoaded) {
        initializeMixinFabricExtras();
        if (mixinClassName.startsWith(AR_GECKOLIB_MIXINS)) {
            return useArFallback(modLoaded, "geckolib");
        }
        if (mixinClassName.startsWith(AR_MAID_MIXINS)) {
            return useArFallback(modLoaded, "touhou_little_maid");
        }
        if (!mixinClassName.startsWith(MIXIN_PACKAGE)) {
            return true;
        }

        String relativeMixinName = mixinClassName.substring(MIXIN_PACKAGE.length());
        for (String baseMixinPrefix : BASE_MIXIN_PACKAGE_PREFIXES) {
            if (relativeMixinName.startsWith(baseMixinPrefix)) {
                return true;
            }
        }

        OptionalMixinIntegration match = null;
        if (FASTCHUNKGEN_DFU_MIXIN.equals(relativeMixinName)) {
            return isClassPresent(FASTCHUNKGEN_DFU_TARGET);
        }
        for (OptionalMixinIntegration integration : OPTIONAL_MIXIN_INTEGRATIONS) {
            if (relativeMixinName.startsWith(integration.mixinPackagePrefix())
                    && (match == null || integration.mixinPackagePrefix().length() > match.mixinPackagePrefix().length())) {
                match = integration;
            }
        }
        if (match == null) {
            return true;
        }
        for (String requiredModId : match.modIds()) {
            if (!modLoaded.test(requiredModId)) {
                return false;
            }
        }
        if (relativeMixinName.startsWith("chloride.gui.accent.")
                && (!modLoaded.test("embeddium") || !isClassPresent("me.srrapero720.chloride.impl.sodium.screens.SaltySettingsScreen")
                || isClassPresent(EMBERBIUM_GUI_ANIMATION))) {
            return false;
        }
        if (relativeMixinName.startsWith(EMBEDDIUM_GUI_MIXINS) && isClassPresent(EMBERBIUM_GUI_ANIMATION)) {
            return false;
        }
        if (relativeMixinName.startsWith(EMBEDDIUM_FADE_MIXINS) && isClassPresent(EMBERBIUM_CHUNK_FADE_IN)) {
            return false;
        }
        if (relativeMixinName.startsWith(EMBEDDIUM_PERF_MIXINS) && isClassPresent(EMBERBIUM_RADIX_SORT)) {
            return false;
        }
        if (EMBEDDIUM_GL_BUFFER_ARENA_MIXIN.equals(relativeMixinName)
                && !isClassPresent(EMBEDDIUM_GL_BUFFER_ARENA_TARGET)) {
            return false;
        }
        if (relativeMixinName.startsWith(OCULUS_PERF_MIXINS) && isClassPresent(EMBERLENS_PASS_TIMERS)) {
            return false;
        }
        if (relativeMixinName.startsWith(OCULUS_SHADOW_CULL_MIXINS) && isClassPresent(EMBERBIUM_RADIX_SORT)) {
            return false;
        }
        if (relativeMixinName.startsWith(OCULUS_FLYWHEEL_MIXINS) && modLoaded.test("irisflw")) {
            return false;
        }
        if (VIETNAM_WORM_MIXIN.equals(relativeMixinName) && !isClassPresent(VIETNAM_WORM_TARGET)) {
            return false;
        }
        return true;
    }

    private static boolean isClassPresent(String binaryName) {
        String resource = binaryName.replace('.', '/') + ".class";
        try {
            ClassLoader loader = FRMCMixinLoadConfig.class.getClassLoader();
            return loader != null && loader.getResource(resource) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean useArFallback(Predicate<String> modLoaded, String modelMod) {
        return modLoaded.test("acceleratedrendering") && modLoaded.test(modelMod)
                && !modLoaded.test("mixinbooster") && !modLoaded.test("connectormod");
    }

    private static boolean isModLoaded(String modId) {
        try {
            return FMLLoader.getLoadingModList().getModFileById(modId) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isModVersion(String modId, String version) {
        try {
            var file = FMLLoader.getLoadingModList().getModFileById(modId);
            return file != null && file.getMods().stream()
                .anyMatch(mod -> modId.equals(mod.getModId()) && version.equals(mod.getVersion().toString()));
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    private record OptionalMixinIntegration(String mixinPackagePrefix, String... modIds) {
    }
}
