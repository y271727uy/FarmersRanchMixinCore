package com.y271727uy.FRMC.mixin.oculus.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import net.irisshaders.iris.shaderpack.IdMap;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Properties;
import java.util.function.BiConsumer;

@Mixin(value = IdMap.class, remap = false)
public abstract class IdMapEmptyEntryMixin {
    @Unique
    private static final Logger FRMC$LOGGER = LogUtils.getLogger();

    @WrapOperation(
        method = {"parseIdMap", "parseBlockMap", "parseRenderTypeMap", "parseDimensionMap"},
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/Properties;forEach(Ljava/util/function/BiConsumer;)V"
        ),
        require = 0
    )
    private static void frmc$skipEmptyPropertyValues(
        Properties properties,
        BiConsumer<Object, Object> action,
        Operation<Void> original
    ) {
        if (!EmbeddiumPortConfig.oculusShaderCacheAndUiFixes()) {
            original.call(properties, action);
            return;
        }
        int[] skipped = {0};
        BiConsumer<Object, Object> filtered = (key, value) -> {
            if (value instanceof String str && str.strip().isEmpty()) {
                skipped[0]++;
                return;
            }
            action.accept(key, value);
        };
        original.call(properties, filtered);
        if (skipped[0] > 0) {
            FRMC$LOGGER.debug("[FRMC] Skipped {} empty Oculus IdMap property entries.", skipped[0]);
        }
    }
}
