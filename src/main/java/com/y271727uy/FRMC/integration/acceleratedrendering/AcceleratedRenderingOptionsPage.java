package com.y271727uy.FRMC.integration.acceleratedrendering;

import com.github.argon4w.acceleratedrendering.configs.FeatureConfig;
import com.github.argon4w.acceleratedrendering.configs.FeatureStatus;
import com.google.common.collect.ImmutableList;
import me.jellysquid.mods.sodium.client.gui.options.Option;
import me.jellysquid.mods.sodium.client.gui.options.OptionFlag;
import me.jellysquid.mods.sodium.client.gui.options.OptionGroup;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpl;
import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
import me.jellysquid.mods.sodium.client.gui.options.control.CyclingControl;
import me.jellysquid.mods.sodium.client.gui.options.control.SliderControl;
import me.jellysquid.mods.sodium.client.gui.options.control.TickBoxControl;
import me.jellysquid.mods.sodium.client.gui.options.storage.OptionStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModList;
import org.embeddedt.embeddium.api.OptionGUIConstructionEvent;
import org.embeddedt.embeddium.client.gui.options.OptionIdentifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 在 Embeddium 视频设置里按功能加几页“加速渲染”设置，直接读写 Accelerated Rendering 自己的 {@link FeatureConfig}。
 *
 * <p>选项名和说明复用 AR 自带的 {@code acceleratedrendering.configuration.*} 翻译；核心设置和模型缓存类型
 * 只在创建缓冲/网格时读取，标记为需要重启，其余功能开关每帧现读，点“应用”即生效。过滤器名单（字符串列表）
 * 不适合在这里编辑，仍走 AR 自己的配置界面。
 */
public final class AcceleratedRenderingOptionsPage {
    /** 页面、分组和选项都挂在 AR 自己的 modid 下，Embeddium 会把它们显示为 AR 的设置。 */
    private static final String MOD_ID = "acceleratedrendering";
    private static final String KEY = MOD_ID + ".configuration.";
    private static final FeatureConfig C = FeatureConfig.CONFIG;

    private static final OptionStorage<Object> STORAGE = new OptionStorage<>() {
        @Override
        public Object getData() {
            return FeatureConfig.SPEC;
        }

        @Override
        public void save() {
            FeatureConfig.SPEC.save();
        }
    };

    private AcceleratedRenderingOptionsPage() {
    }

    public static void register() {
        OptionGUIConstructionEvent.BUS.addListener(AcceleratedRenderingOptionsPage::onGuiConstruction);
    }

    private static void onGuiConstruction(OptionGUIConstructionEvent event) {
        // 配置还没加载时 get()/set() 会抛异常。Vulkan 下不隐藏：AR 的 mixin 被 VulkanForge 取消，
        // 这些页由 VulkanForge 按 acceleratedrendering 命名空间整页置灰并注明 Vulkan 下不可用。
        if (!FeatureConfig.SPEC.isLoaded()) {
            return;
        }

        page(event, "entity", group("entity",
            status("accelerated_entity_rendering.feature_status", C.acceleratedEntityRenderingFeatureStatus),
            cycle("accelerated_entity_rendering.default_pipeline", C.acceleratedEntityRenderingDefaultPipeline),
            restart(cycle("accelerated_entity_rendering.mesh_type", C.acceleratedEntityRenderingMeshType)),
            status("accelerated_entity_rendering.gui_acceleration", C.acceleratedEntityRenderingGuiAcceleration)));
        page(event, "item", group("item",
            status("accelerated_item_rendering.feature_status", C.acceleratedItemRenderingFeatureStatus),
            cycle("accelerated_item_rendering.default_pipeline", C.acceleratedItemRenderingDefaultPipeline),
            restart(cycle("accelerated_item_rendering.mesh_type", C.acceleratedItemRenderingMeshType)),
            status("accelerated_item_rendering.bake_mesh_for_quads", C.acceleratedItemRenderingBakeMeshForQuads),
            status("accelerated_item_rendering.hand_acceleration", C.acceleratedItemRenderingHandAcceleration),
            status("accelerated_item_rendering.gui_acceleration", C.acceleratedItemRenderingGuiAcceleration),
            status("accelerated_item_rendering.gui_item_batching", C.acceleratedItemRenderingGuiItemBatching),
            status("accelerated_item_rendering.merge_gui_item_batching", C.acceleratedItemRenderingMergeGuiItemBatches)));
        page(event, "text", group("text",
            status("accelerated_text_rendering.feature_status", C.acceleratedTextRenderingFeatureStatus),
            cycle("accelerated_text_rendering.default_pipeline", C.acceleratedTextRenderingDefaultPipeline),
            restart(cycle("accelerated_text_rendering.mesh_type", C.acceleratedTextRenderingMeshType))));
        page(event, "culling", group("culling",
            status("orientation_culling.feature_status", C.orientationCullingFeatureStatus),
            status("orientation_culling.default_culling", C.orientationCullingDefaultCulling),
            status("orientation_culling.ignore_cull_state", C.orientationCullingIgnoreCullState)));
        page(event, "filter", group("filter",
            status("filter.feature_status", C.filterFeatureStatus),
            status("filter.menu_filter", C.filterMenuFilter),
            cycle("filter.menu_filter_type", C.filterMenuFilterType),
            status("filter.entity_filter", C.filterEntityFilter),
            cycle("filter.entity_filter_type", C.filterEntityFilterType),
            status("filter.block_entity_filter", C.filterBlockEntityFilter),
            cycle("filter.block_entity_filter_type", C.filterBlockEntityFilterType),
            status("filter.item_filter", C.filterItemFilter),
            cycle("filter.item_filter_type", C.filterItemFilterType),
            status("filter.stage_filter", C.filterStageFilter),
            cycle("filter.stage_filter_type", C.filterStageFilterType)));

        ImmutableList.Builder<OptionGroup> compat = ImmutableList.builder();
        if (ModList.get().isLoaded("oculus")) {
            compat.add(group("iris",
                status("iris_compatibility.feature_status", C.irisCompatFeatureStatus),
                status("iris_compatibility.orientation_culling_compatibility", C.irisCompatOrientationCullingCompat),
                status("iris_compatibility.shadow_culling", C.irisCompatShadowCulling),
                status("iris_compatibility.polygon_processing", C.irisCompatPolygonProcessing)));
        }
        if (ModList.get().isLoaded("curios")) {
            compat.add(group("curios",
                status("curios_compatibility.feature_status", C.curiosCompatFeatureStatus),
                status("curios_compatibility.layer_acceleration", C.curiosCompatLayerAcceleration),
                status("curios_compatibility.item_filter", C.curiosItemFilter),
                cycle("curios_compatibility.item_filter_type", C.curiosItemFilterType)));
        }
        compat.add(group("mods",
            status("mods_compatibility.feature_status", C.modsFeatureStatus),
            status("mods_compatibility.vanilla_fix_feature_status", C.modsVanillaFixFeatureStatus),
            status("mods_compatibility.vanilla_feature_status", C.modsVanillaFeatureStatus),
            status("mods_compatibility.emf_feature_status", C.modsEmfFeatureStatus),
            status("mods_compatibility.gecko_feature_status", C.modsGeckoFeatureStatus),
            status("mods_compatibility.tlm_feature_status", C.modsTlmFeatureStatus),
            status("mods_compatibility.sbm_feature_status", C.modsSbmFeatureStatus),
            status("mods_compatibility.ftb_feature_status", C.modsFtbFeatureStatus),
            status("mods_compatibility.sophisticated_feature_status", C.modsSophisticatedFeatureStatus),
            status("mods_compatibility.modernui_feature_status", C.modsModernUIFeatureStatus)));
        page(event, "compatibility", compat.build().toArray(OptionGroup[]::new));

        page(event, "core", group("core",
            restart(slider("core_settings.sparse_threshold", C.coreSparseThreshold, 16, 128, 16)),
            restart(slider("core_settings.pooled_ring_buffer_size", C.corePooledRingBufferSize, 1, 16, 1)),
            restart(slider("core_settings.pooled_batching_size", C.corePooledBatchingSize, 16, 512, 16)),
            restart(slider("core_settings.cached_image_size", C.coreCachedImageSize, 8, 128, 8)),
            restart(slider("core_settings.dynamic_uv_resolution", C.coreDynamicUVResolution, 16, 256, 16)),
            restart(cycle("core_settings.draw_method_type", C.coreDrawMethodType)),
            restart(cycle("core_settings.mesh_collector_type", C.coreMeshCollectorType)),
            restart(status("core_settings.debug_context", C.coreDebugContextEnabled)),
            restart(status("core_settings.force_translucent_acceleration", C.coreForceTranslucentAcceleration)),
            restart(cycle("core_settings.mesh_info_cache_type", C.coreMeshInfoCacheType)),
            restart(cycle("core_settings.layer_storage_type", C.coreLayerStorageType)),
            restart(cycle("core_settings.mesh_merge_type", C.coreMeshMergeType)),
            restart(status("core_settings.cache_dynamic_render_type", C.coreCacheDynamicRenderType)),
            restart(cycle("core_settings.viewport_binding_state", C.coreViewportBindingType)),
            restart(cycle("core_settings.scissor_binding_state", C.coreScissorBindingType))),
            group("restoring",
            restart(status("core_settings.block_buffer_binding_restoring.feature_status", C.restoringFeatureStatus)),
            restart(cycle("core_settings.block_buffer_binding_restoring.binding_cache_type", C.restoringBindingCacheType)),
            restart(cycle("core_settings.block_buffer_binding_restoring.shader_storage_type", C.restoringShaderStorageType)),
            restart(cycle("core_settings.block_buffer_binding_restoring.atomic_counter_type", C.restoringAtomicCounterType)),
            restart(slider("core_settings.block_buffer_binding_restoring.shader_storage_range", C.restoringShaderStorageRange, 0, 9, 1)),
            restart(slider("core_settings.block_buffer_binding_restoring.atomic_counter_range", C.restoringAtomicCounterRange, 0, 1, 1))));
    }

    /** 每个功能一页，挂在 AR 的 modid 下；侧边栏按 mod 归组，页名只写功能。 */
    private static void page(OptionGUIConstructionEvent event, String path, OptionGroup... groups) {
        event.addPage(new OptionPage(
            OptionIdentifier.create(new ResourceLocation(MOD_ID, "page/" + path)),
            Component.translatable("frmc.embeddium.page.accelerated_rendering." + path),
            ImmutableList.copyOf(groups)));
    }

    private static OptionGroup group(String path, OptionImpl.Builder<?, ?>... options) {
        OptionGroup.Builder builder = OptionGroup.createBuilder().setId(new ResourceLocation(MOD_ID, path));
        for (OptionImpl.Builder<?, ?> option : options) {
            builder.add(option.build());
        }
        return builder.build();
    }

    private static <T> OptionImpl.Builder<Object, T> base(Class<T> type, String key) {
        return OptionImpl.createBuilder(type, STORAGE)
            .setId(new ResourceLocation(MOD_ID, key))
            .setName(Component.translatable(KEY + key))
            .setTooltip(Component.translatable(KEY + key + ".tooltip"));
    }

    private static <S, T> OptionImpl.Builder<S, T> restart(OptionImpl.Builder<S, T> builder) {
        return builder.setFlags(OptionFlag.REQUIRES_GAME_RESTART);
    }

    private static OptionImpl.Builder<Object, Boolean> status(String key, ForgeConfigSpec.ConfigValue<FeatureStatus> value) {
        return base(boolean.class, key)
            .setControl(TickBoxControl::new)
            .setBinding((storage, enabled) -> value.set(enabled ? FeatureStatus.ENABLED : FeatureStatus.DISABLED),
                storage -> value.get() == FeatureStatus.ENABLED);
    }

    private static OptionImpl.Builder<Object, Integer> slider(String key, ForgeConfigSpec.IntValue value, int min, int max, int step) {
        return base(int.class, key)
            .setControl(option -> new SliderControl(option, min, max, step, v -> Component.literal(Integer.toString(v))))
            .setBinding((storage, v) -> value.set(v), storage -> value.get());
    }

    private static <E extends Enum<E>> OptionImpl.Builder<Object, E> cycle(String key, ForgeConfigSpec.ConfigValue<E> value) {
        Class<E> type = value.getDefault().getDeclaringClass();
        E[] constants = type.getEnumConstants();
        List<Component> names = new ArrayList<>(constants.length);
        for (E constant : constants) {
            String id = constant.name().toLowerCase(Locale.ROOT);
            names.add(Component.translatableWithFallback("frmc.embeddium.ar.value." + id, constant.name()));
        }
        return base(type, key)
            .setControl(option -> new CyclingControl<>(option, type, names.toArray(Component[]::new)))
            .setBinding((storage, v) -> value.set(v), storage -> value.get());
    }
}
