package com.y271727uy.FRMC.integration.sereneseasons;

import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.FRMCMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.lang.reflect.Field;

/**
 * Serene Seasons 的 {@code MixinLevelRenderer} 往 {@link LevelRenderer} 里加了 {@code renderSnowAndRain_level} 和
 * {@code renderSnowAndRain_biome}：每次渲染雨雪时记下当前世界和群系，之后从不清空。退回标题后，这两个字段仍拉着
 * 上一个 ClientLevel（连同它的全部客户端区块），直到下次进世界渲染雨雪才被覆盖。
 *
 * <p>Serene Seasons 只在 {@code renderSnowAndRain_getBiome} 里先写这两个字段、紧接着在
 * {@code renderSnowAndRain_hasPrecipitation} 里读，中间不会跨帧，所以在帧与帧之间置空是安全的。
 *
 * <p>字段是别的 mod 的 mixin 加的，这里用反射而不是 {@code @Shadow}：后者依赖两个 mixin 的应用顺序；
 * 反射找不到字段时（Serene Seasons 改了实现）什么也不做。
 */
@Mod.EventBusSubscriber(value = Dist.CLIENT, modid = FRMCMod.MODID)
public final class SereneSeasonsClientRelease {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String[] FIELDS = {"renderSnowAndRain_level", "renderSnowAndRain_biome"};
    private static Field[] fields;
    private static boolean unavailable;

    private SereneSeasonsClientRelease() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        release();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            release();
        }
    }

    private static void release() {
        if (unavailable || !ModList.get().isLoaded("sereneseasons")) {
            return;
        }
        LevelRenderer renderer = Minecraft.getInstance().levelRenderer;
        if (renderer == null) {
            return;
        }
        try {
            if (fields == null) {
                Field[] found = new Field[FIELDS.length];
                for (int i = 0; i < FIELDS.length; i++) {
                    found[i] = LevelRenderer.class.getDeclaredField(FIELDS[i]);
                    found[i].setAccessible(true);
                }
                fields = found;
            }
            for (Field field : fields) {
                field.set(renderer, null);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            unavailable = true;
            LOGGER.debug("[FRMC] Could not release Serene Seasons LevelRenderer fields", e);
        }
    }
}
