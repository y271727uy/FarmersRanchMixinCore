package com.y271727uy.FRMC.integration.modernui;

import com.google.common.collect.ImmutableList;
import icyllis.modernui.mc.Config;
import icyllis.modernui.mc.ConfigItem;
import icyllis.modernui.mc.MuiPlatform;
import me.jellysquid.mods.sodium.client.gui.options.OptionGroup;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpl;
import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
import me.jellysquid.mods.sodium.client.gui.options.control.CyclingControl;
import me.jellysquid.mods.sodium.client.gui.options.control.SliderControl;
import me.jellysquid.mods.sodium.client.gui.options.control.TickBoxControl;
import me.jellysquid.mods.sodium.client.gui.options.storage.OptionStorage;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.Range;
import org.embeddedt.embeddium.api.OptionGUIConstructionEvent;
import org.embeddedt.embeddium.client.gui.options.OptionIdentifier;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * 在 Embeddium 视频设置里按 Modern UI 的分类加几页设置，读写 Modern UI 自己的 {@link Config}，只放画面相关的项
 * （屏幕/模糊、提示框、文字渲染）；字体列表、触控参数等仍在 Modern UI 自己的偏好设置里改。
 *
 * <p>点“应用”时和 Modern UI 偏好设置界面的做法一致：先 {@code reload()} 让改动生效，再
 * {@link MuiPlatform#saveConfig} 落盘。页面、分组、选项 ID 都挂在 modernui 的 modid 下。
 */
public final class ModernUiOptionsPage {
    private static final String MOD_ID = "modernui";
    private static final String KEY = "modernui.center.";

    private static final OptionStorage<Object> CLIENT = storage(Config.TYPE_CLIENT);
    private static final OptionStorage<Object> TEXT = storage(Config.TYPE_TEXT);

    private ModernUiOptionsPage() {
    }

    public static void register() {
        OptionGUIConstructionEvent.BUS.addListener(ModernUiOptionsPage::onGuiConstruction);
    }

    private static OptionStorage<Object> storage(int type) {
        return new OptionStorage<>() {
            @Override
            public Object getData() {
                return type;
            }

            @Override
            public void save() {
                if (type == Config.TYPE_TEXT) {
                    Config.TEXT.reload();
                } else {
                    Config.CLIENT.reload();
                }
                MuiPlatform.get().saveConfig(type);
            }
        };
    }

    private static void onGuiConstruction(OptionGUIConstructionEvent event) {
        // Forge 版 Modern UI 并非每个 ConfigItem 都有对应配置项，缺的字段为 null，各 helper 遇到 null 就跳过该选项。
        Config.Client c = Config.CLIENT;
        Config.Text t = Config.TEXT;
        if (c == null || t == null) {
            return;
        }

        page(event, "screen", "screen",
            group("blur",
                toggle(CLIENT, "screen.blurEffect", c.mBlurEffect),
                toggle(CLIENT, "screen.additionalBlurEffect", c.mAdditionalBlurEffect),
                toggle(CLIENT, "screen.blurWithBackground", c.mBlurWithBackground),
                toggle(CLIENT, "screen.overrideVanillaBlur", c.mOverrideVanillaBlur),
                slider(CLIENT, "screen.blurRadius", c.mBlurRadius),
                slider(CLIENT, "screen.backgroundDuration", c.mBackgroundDuration),
                toggle(CLIENT, "screen.inventoryPause", c.mInventoryPause)),
            group("window",
                windowMode(c.mWindowMode),
                slider(CLIENT, "screen.framerateInactive", c.mFramerateInactive),
                slider(CLIENT, "screen.framerateMinimized", c.mFramerateMinimized),
                percent(CLIENT, "screen.masterVolumeInactive", c.mMasterVolumeInactive),
                percent(CLIENT, "screen.masterVolumeMinimized", c.mMasterVolumeMinimized)));
        page(event, "tooltip", "tooltip",
            group("tooltip",
                toggle(CLIENT, "extension.tooltip", c.mTooltip),
                toggle(CLIENT, "tooltip.roundedShapes", c.mRoundedTooltip),
                toggle(CLIENT, "tooltip.centerTitle", c.mCenterTooltipTitle),
                toggle(CLIENT, "tooltip.titleBreak", c.mTooltipTitleBreak),
                toggle(CLIENT, "tooltip.exactPositioning", c.mExactTooltipPositioning),
                toggle(CLIENT, "tooltip.adaptiveColors", c.mAdaptiveTooltipColors),
                slider(CLIENT, "tooltip.borderCycle", c.mTooltipCycle),
                slider(CLIENT, "tooltip.arrowScrollFactor", c.mTooltipArrowScrollFactor)));
        page(event, "text", "textRendering",
            group("text_sdf",
                toggle(TEXT, "text.allowShadow", t.mAllowShadow),
                toggle(TEXT, "text.fixedResolution", t.mFixedResolution),
                toggle(TEXT, "text.textShadersInWorld", t.mUseTextShadersInWorld),
                toggle(TEXT, "text.smartSDFShaders", t.mSmartSDFShaders),
                toggle(TEXT, "text.computeDeviceFontSize", t.mComputeDeviceFontSize),
                toggle(TEXT, "text.allowSDFTextIn2D", t.mAllowSDFTextIn2D),
                slider(TEXT, "text.minPixelDensityForSDF", t.mMinPixelDensityForSDF)),
            group("text_font",
                toggle(TEXT, "font.antiAliasing", t.mAntiAliasing),
                toggle(TEXT, "font.linearSampling", t.mLinearSamplingA8Atlas),
                toggle(TEXT, "font.linearMetrics", t.mLinearMetrics)),
            group("text_layout",
                toggle(TEXT, "text.useComponentCache", t.mUseComponentCache),
                toggle(TEXT, "text.allowAsyncLayout", t.mAllowAsyncLayout),
                slider(TEXT, "text.cacheLifespan", t.mCacheLifespan)));
    }

    /** 按 Modern UI 自己的分类一页；页名用它的 {@code modernui.center.category.*}。缺失的组跳过，整页都缺就不加。 */
    private static void page(OptionGUIConstructionEvent event, String path, String category, OptionGroup... groups) {
        ImmutableList.Builder<OptionGroup> present = ImmutableList.builder();
        for (OptionGroup group : groups) {
            if (group != null) {
                present.add(group);
            }
        }
        ImmutableList<OptionGroup> built = present.build();
        if (!built.isEmpty()) {
            event.addPage(new OptionPage(
                OptionIdentifier.create(new ResourceLocation(MOD_ID, "page/" + path)),
                Component.translatable(KEY + "category." + category),
                built));
        }
    }

    /** 跳过缺失的选项；整组都缺时返回 null（Embeddium 不接受空分组）。 */
    @Nullable
    private static OptionGroup group(String path, OptionImpl.Builder<?, ?>... options) {
        OptionGroup.Builder builder = OptionGroup.createBuilder().setId(new ResourceLocation(MOD_ID, path));
        boolean any = false;
        for (OptionImpl.Builder<?, ?> option : options) {
            if (option != null) {
                builder.add(option.build());
                any = true;
            }
        }
        return any ? builder.build() : null;
    }

    private static <T> OptionImpl.Builder<Object, T> base(OptionStorage<Object> storage, Class<T> type, String key) {
        String name = KEY + key;
        // Modern UI 只给部分选项写了说明；没有的就用选项名，免得显示原始 key。
        String tooltip = I18n.exists(name + ".tooltip") ? name + ".tooltip" : name;
        return OptionImpl.createBuilder(type, storage)
            .setId(new ResourceLocation(MOD_ID, key.toLowerCase(Locale.ROOT)))
            .setName(Component.translatable(name))
            .setTooltip(Component.translatable(tooltip));
    }

    private static OptionImpl.Builder<Object, Boolean> toggle(OptionStorage<Object> storage, String key, ConfigItem<Boolean> item) {
        if (item == null) {
            return null;
        }
        return base(storage, boolean.class, key)
            .setControl(TickBoxControl::new)
            .setBinding((s, v) -> item.set(v), s -> item.get());
    }

    private static OptionImpl.Builder<Object, Integer> slider(OptionStorage<Object> storage, String key, ConfigItem<Integer> item) {
        Range<Integer> range = item != null ? item.getRange() : null;
        if (range == null) {
            return null;
        }
        int min = range.getMinimum();
        int max = range.getMaximum();
        return base(storage, int.class, key)
            .setControl(option -> new SliderControl(option, min, max, 1, v -> Component.literal(Integer.toString(v))))
            .setBinding((s, v) -> item.set(v), s -> Math.max(min, Math.min(max, item.get())));
    }

    /** 0..1 的倍数按百分比显示，滑条步进 1%。 */
    private static OptionImpl.Builder<Object, Integer> percent(OptionStorage<Object> storage, String key, ConfigItem<Double> item) {
        if (item == null) {
            return null;
        }
        return base(storage, int.class, key)
            .setControl(option -> new SliderControl(option, 0, 100, 1, v -> Component.literal(v + "%")))
            .setBinding((s, v) -> item.set(v / 100.0), s -> (int) Math.round(Math.max(0, Math.min(1, item.get())) * 100));
    }

    private static OptionImpl.Builder<Object, Config.Client.WindowMode> windowMode(ConfigItem<Config.Client.WindowMode> item) {
        if (item == null) {
            return null;
        }
        Config.Client.WindowMode[] modes = Config.Client.WindowMode.values();
        Component[] names = new Component[modes.length];
        for (int i = 0; i < modes.length; i++) {
            names[i] = Component.translatable("modernui.windowMode." + modes[i].name().toLowerCase(Locale.ROOT));
        }
        return base(CLIENT, Config.Client.WindowMode.class, "screen.windowMode")
            .setControl(option -> new CyclingControl<>(option, Config.Client.WindowMode.class, names))
            .setBinding((s, v) -> item.set(v), s -> item.get());
    }
}
