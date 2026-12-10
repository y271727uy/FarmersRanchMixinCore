package com.y271727uy.FRMC.integration.flerovium;

import com.google.common.collect.ImmutableList;
import com.moepus.flerovium.Config;
import com.moepus.flerovium.ConfigParser;
import me.jellysquid.mods.sodium.client.gui.options.OptionFlag;
import me.jellysquid.mods.sodium.client.gui.options.OptionGroup;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpact;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpl;
import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
import me.jellysquid.mods.sodium.client.gui.options.control.TickBoxControl;
import me.jellysquid.mods.sodium.client.gui.options.storage.OptionStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.embeddedt.embeddium.api.OptionGUIConstructionEvent;
import org.embeddedt.embeddium.client.gui.options.OptionIdentifier;

import java.util.function.Function;

/**
 * 在 Embeddium 视频设置里加一页 Flerovium 设置，读写它的 {@code config/flerovium.json}。
 *
 * <p>Flerovium 渲染时直接读 {@link ConfigParser#getConfig()} 返回的同一个对象的字段，所以改字段即时生效，
 * 点“应用”时再用它自己的 {@link ConfigParser#saveConfig()} 落盘。“关闭声音距离剔除”是它的 mixin 插件
 * 在启动时决定的，标记为需要重启。Flerovium 没有自带翻译，选项文字在 FRMC 的语言文件里。
 */
public final class FleroviumOptionsPage {
    private static final String MOD_ID = "flerovium";
    private static final String KEY = "frmc.embeddium.flerovium.";

    private static final OptionStorage<Config> STORAGE = new OptionStorage<>() {
        @Override
        public Config getData() {
            return ConfigParser.getConfig();
        }

        @Override
        public void save() {
            ConfigParser.saveConfig();
        }
    };

    private FleroviumOptionsPage() {
    }

    public static void register() {
        OptionGUIConstructionEvent.BUS.addListener(FleroviumOptionsPage::onGuiConstruction);
    }

    private static void onGuiConstruction(OptionGUIConstructionEvent event) {
        if (ConfigParser.getConfig() == null) {
            return;
        }

        event.addPage(new OptionPage(
            OptionIdentifier.create(new ResourceLocation(MOD_ID, "page/general")),
            Component.translatable(KEY + "page"),
            ImmutableList.of(
                group("culling",
                    toggle("entity_back_face_culling", OptionImpact.MEDIUM,
                        c -> c.entityBackFaceCulling, (c, v) -> c.entityBackFaceCulling = v),
                    toggle("item_back_face_culling", OptionImpact.MEDIUM,
                        c -> c.itemBackFaceCulling, (c, v) -> c.itemBackFaceCulling = v)),
                group("particles",
                    toggle("reduce_terrain_particles", OptionImpact.LOW,
                        c -> c.reduceTerrainParticles, (c, v) -> c.reduceTerrainParticles = v)),
                group("sound",
                    toggle("disable_sound_distance_cull", OptionImpact.LOW,
                        c -> c.disableSoundDistanceCull, (c, v) -> c.disableSoundDistanceCull = v)
                        .setFlags(OptionFlag.REQUIRES_GAME_RESTART)))));
    }

    private static OptionGroup group(String path, OptionImpl.Builder<?, ?>... options) {
        OptionGroup.Builder builder = OptionGroup.createBuilder().setId(new ResourceLocation(MOD_ID, path));
        for (OptionImpl.Builder<?, ?> option : options) {
            builder.add(option.build());
        }
        return builder.build();
    }

    private static OptionImpl.Builder<Config, Boolean> toggle(String key, OptionImpact impact,
                                                              Function<Config, Boolean> getter, BooleanSetter setter) {
        return OptionImpl.createBuilder(boolean.class, STORAGE)
            .setId(new ResourceLocation(MOD_ID, key))
            .setName(Component.translatable(KEY + key + ".name"))
            .setTooltip(Component.translatable(KEY + key + ".tooltip"))
            .setControl(TickBoxControl::new)
            .setImpact(impact)
            .setBinding(setter::set, getter);
    }

    @FunctionalInterface
    private interface BooleanSetter {
        void set(Config config, boolean value);
    }
}
