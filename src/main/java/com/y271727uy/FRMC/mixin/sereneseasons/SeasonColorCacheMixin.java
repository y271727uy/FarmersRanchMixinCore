package com.y271727uy.FRMC.mixin.sereneseasons;

import java.util.Collection;
import java.util.Collections;

import com.google.common.collect.Multimap;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.y271727uy.FRMC.integration.sereneseasons.SeasonColorCache;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import sereneseasons.api.season.ISeasonColorProvider;

/**
 * 缓存 {@code SeasonColorHandlers.resolveColors} 里的 {@code SeasonColorUtil.applySeasonal*Colouring} 调用。
 * 另外在没有任何 override 时跳过 override 表查询。注册表反查和季节状态仍按原样执行。见 {@link SeasonColorCache}。
 */
@Pseudo
@Mixin(targets = "sereneseasons.season.SeasonColorHandlers", remap = false)
public abstract class SeasonColorCacheMixin {
    @WrapOperation(
        method = "resolveColors",
        at = @At(value = "INVOKE",
            target = "Lsereneseasons/util/SeasonColorUtil;applySeasonalGrassColouring(Lsereneseasons/api/season/ISeasonColorProvider;Lnet/minecraft/core/Holder;I)I"),
        remap = false,
        require = 1
    )
    private static int frmc$cacheGrass(ISeasonColorProvider provider, Holder<Biome> holder, int original,
            Operation<Integer> op) {
        return frmc$cached(SeasonColorCache.GRASS, provider, holder, original, op);
    }

    @WrapOperation(
        method = "resolveColors",
        at = @At(value = "INVOKE",
            target = "Lsereneseasons/util/SeasonColorUtil;applySeasonalFoliageColouring(Lsereneseasons/api/season/ISeasonColorProvider;Lnet/minecraft/core/Holder;I)I"),
        remap = false,
        require = 1
    )
    private static int frmc$cacheFoliage(ISeasonColorProvider provider, Holder<Biome> holder, int original,
            Operation<Integer> op) {
        return frmc$cached(SeasonColorCache.FOLIAGE, provider, holder, original, op);
    }

    /**
     * {@code HashMultimap.get} 即使没有任何 override 也会新建一个包装集合。表为空时（{@code isEmpty()} 只读计数字段）
     * 直接返回共享的空列表；只要有模组注册过 override，就完全走原调用。
     */
    @WrapOperation(
        method = "resolveColors",
        at = @At(value = "INVOKE",
            target = "Lcom/google/common/collect/Multimap;get(Ljava/lang/Object;)Ljava/util/Collection;"),
        remap = false,
        require = 1
    )
    private static Collection<?> frmc$skipEmptyOverrides(Multimap<?, ?> overrides, Object type,
            Operation<Collection<?>> op) {
        if (overrides.isEmpty()) {
            return Collections.emptyList();
        }
        return op.call(overrides, type);
    }

    private static int frmc$cached(int type, ISeasonColorProvider provider, Holder<Biome> holder, int original,
            Operation<Integer> op) {
        ClientLevel level = Minecraft.getInstance().level;
        if (!SeasonColorCache.enabled() || level == null || provider == null || holder == null) {
            return op.call(provider, holder, original);
        }
        Object dimension = level.dimension();
        SeasonColorCache.Entry[] table = SeasonColorCache.table();
        SeasonColorCache.Entry hit = SeasonColorCache.find(table, type, holder, provider, dimension, original);
        if (hit != null) {
            return hit.result();
        }
        int result = op.call(provider, holder, original);
        SeasonColorCache.store(table, type, holder, provider, dimension, original, result);
        return result;
    }
}
