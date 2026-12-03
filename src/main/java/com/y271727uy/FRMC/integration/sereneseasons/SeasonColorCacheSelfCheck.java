package com.y271727uy.FRMC.integration.sereneseasons;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.biome.Biome;

import sereneseasons.api.season.ISeasonColorProvider;
import sereneseasons.api.season.Season;
import sereneseasons.util.SeasonColorUtil;

/**
 * 客户端自检：遍历所有群系 × 所有子季节/热带季节 × 若干 original，把直接调用 SS 的结果和缓存返回的结果逐个比较。
 * GameTest 跑在服务端拿不到 {@code Minecraft.level}，所以用客户端命令 {@code /frmc_seasoncolors verify}。
 */
final class SeasonColorCacheSelfCheck {
    private SeasonColorCacheSelfCheck() {
    }

    private record Sample(int type, Holder<Biome> holder, ISeasonColorProvider provider, int original, int expected) {
    }

    static int run(CommandSourceStack source) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            source.sendFailure(Component.translatable("frmc.sereneseasons.color_cache.verify.no_level"));
            return 0;
        }
        List<ISeasonColorProvider> providers = new ArrayList<>();
        Collections.addAll(providers, Season.SubSeason.values());
        Collections.addAll(providers, Season.TropicalSeason.values());

        Random random = new Random(0L);
        List<Sample> samples = new ArrayList<>();
        int impure = 0;
        for (Holder<Biome> holder : level.registryAccess().registryOrThrow(Registries.BIOME).holders().toList()) {
            Biome biome = holder.value();
            int[] grass = {
                biome.getGrassColor(0, 0), biome.getGrassColor(137, -4021), biome.getGrassColor(-9000, 512),
                biome.getGrassColor(30000, 30000), random.nextInt() & 0xFFFFFF
            };
            int[] foliage = {biome.getFoliageColor(), random.nextInt() & 0xFFFFFF};
            for (ISeasonColorProvider provider : providers) {
                for (int original : grass) {
                    int expected = SeasonColorUtil.applySeasonalGrassColouring(provider, holder, original);
                    if (expected != SeasonColorUtil.applySeasonalGrassColouring(provider, holder, original)) {
                        impure++;
                    }
                    samples.add(new Sample(SeasonColorCache.GRASS, holder, provider, original, expected));
                }
                for (int original : foliage) {
                    int expected = SeasonColorUtil.applySeasonalFoliageColouring(provider, holder, original);
                    if (expected != SeasonColorUtil.applySeasonalFoliageColouring(provider, holder, original)) {
                        impure++;
                    }
                    samples.add(new Sample(SeasonColorCache.FOLIAGE, holder, provider, original, expected));
                }
            }
        }

        // 打乱顺序填满表再回读：大量冲突覆盖下，凡是命中的条目都必须与直接计算一致。
        Object dimension = level.dimension();
        SeasonColorCache.invalidate();
        SeasonColorCache.Entry[] table = SeasonColorCache.table();
        Collections.shuffle(samples, random);
        for (Sample s : samples) {
            SeasonColorCache.store(table, s.type(), s.holder(), s.provider(), dimension, s.original(), s.expected());
        }
        int hits = 0;
        int mismatches = 0;
        for (Sample s : samples) {
            SeasonColorCache.Entry e = SeasonColorCache.find(table, s.type(), s.holder(), s.provider(), dimension, s.original());
            if (e != null) {
                hits++;
                if (e.result() != s.expected()) {
                    mismatches++;
                }
            }
        }
        SeasonColorCache.invalidate();

        // 端到端：经过真正的 resolver（含 SS 的 mixin 路径），冷缓存与热缓存结果必须一致。
        int resolverMismatches = 0;
        int[][] coords = {{0, 0}, {137, -4021}, {-9000, 512}};
        for (Holder<Biome> holder : level.registryAccess().registryOrThrow(Registries.BIOME).holders().toList()) {
            Biome biome = holder.value();
            for (int[] c : coords) {
                SeasonColorCache.invalidate();
                int coldGrass = BiomeColors.GRASS_COLOR_RESOLVER.getColor(biome, c[0], c[1]);
                int coldFoliage = BiomeColors.FOLIAGE_COLOR_RESOLVER.getColor(biome, c[0], c[1]);
                if (coldGrass != BiomeColors.GRASS_COLOR_RESOLVER.getColor(biome, c[0], c[1])) {
                    resolverMismatches++;
                }
                if (coldFoliage != BiomeColors.FOLIAGE_COLOR_RESOLVER.getColor(biome, c[0], c[1])) {
                    resolverMismatches++;
                }
            }
        }
        SeasonColorCache.invalidate();

        boolean ok = mismatches == 0 && impure == 0 && resolverMismatches == 0;
        Component message = Component.translatable(
            ok ? "frmc.sereneseasons.color_cache.verify.passed" : "frmc.sereneseasons.color_cache.verify.failed",
            samples.size(), hits, mismatches, impure, resolverMismatches,
            Component.translatable(SeasonColorCache.enabled()
                ? "frmc.sereneseasons.color_cache.enabled" : "frmc.sereneseasons.color_cache.disabled"));
        if (ok) {
            source.sendSuccess(() -> message, false);
        } else {
            source.sendFailure(message);
        }
        return ok ? 1 : 0;
    }
}
