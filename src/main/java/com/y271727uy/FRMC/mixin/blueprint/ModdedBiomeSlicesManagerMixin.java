package com.y271727uy.FRMC.mixin.blueprint;

import com.mojang.logging.LogUtils;
import com.teamabnormals.blueprint.common.world.modification.ModdedBiomeSource;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 *我他妈早晚给这个傻逼来一个overwiter
 **/
@Mixin(targets = "com.teamabnormals.blueprint.common.world.modification.ModdedBiomeSlicesManager", remap = false)
public abstract class ModdedBiomeSlicesManagerMixin {
    private static final Logger FRMC$LOGGER = LogUtils.getLogger();

    @Inject(
        method = "lambda$onServerAboutToStart$3",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private static void frmc$sortFeaturesWithCycleFallback(
        ModdedBiomeSource source,
        ChunkGenerator generator,
        CallbackInfoReturnable<List<FeatureSorter.StepFeatureData>> cir
    ) {
        List<Holder<Biome>> biomes = List.copyOf(source.possibleBiomes());
        try {
            cir.setReturnValue(FeatureSorter.buildFeaturesPerStep(
                biomes,
                holder -> generator.getBiomeGenerationSettings(holder).features(),
                true
            ));
            return;
        } catch (IllegalStateException cycle) {
            if (!FRMC$isFeatureOrderCycle(cycle)) {
                throw cycle;
            }

            List<FeatureSorter.StepFeatureData> result = FRMC$sortFeatureUnionWithoutCycles(biomes, generator);
            FRMC$LOGGER.warn(
                "Blueprint feature order cycle fallback preserved all {} biome sources and their placed features",
                biomes.size()
            );
            cir.setReturnValue(result);
        }
    }

    @Unique
    private static List<FeatureSorter.StepFeatureData> FRMC$sortFeatureUnionWithoutCycles(
        List<Holder<Biome>> biomes,
        ChunkGenerator generator
    ) {
        List<List<HolderSet<PlacedFeature>>> featuresByBiome = biomes.stream()
            .map(holder -> generator.getBiomeGenerationSettings(holder).features())
            .toList();
        int stepCount = featuresByBiome.stream().mapToInt(List::size).max().orElse(0);
        List<HolderSet<PlacedFeature>> mergedSteps = new ArrayList<>(stepCount);

        for (int step = 0; step < stepCount; step++) {
            LinkedHashMap<PlacedFeature, Holder<PlacedFeature>> uniqueFeatures = new LinkedHashMap<>();
            for (List<HolderSet<PlacedFeature>> biomeFeatures : featuresByBiome) {
                if (step >= biomeFeatures.size()) continue;
                for (Holder<PlacedFeature> holder : biomeFeatures.get(step)) {
                    uniqueFeatures.putIfAbsent(holder.value(), holder);
                }
            }
            mergedSteps.add(HolderSet.direct(List.copyOf(uniqueFeatures.values())));
        }

        List<List<HolderSet<PlacedFeature>>> cycleFreeInput = List.of(List.copyOf(mergedSteps));
        return FeatureSorter.buildFeaturesPerStep(cycleFreeInput, ignored -> mergedSteps, false);
    }

    private static boolean FRMC$isFeatureOrderCycle(IllegalStateException exception) {
        String message = exception.getMessage();
        return message != null && message.startsWith("Feature order cycle found");
    }
}