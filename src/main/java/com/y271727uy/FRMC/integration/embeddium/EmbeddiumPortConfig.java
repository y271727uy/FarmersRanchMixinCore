package com.y271727uy.FRMC.integration.embeddium;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

public final class EmbeddiumPortConfig {
    public enum AccentColor {
        PURPLE(0xFFCF7CB6),
        SODIUM_ANGELICA(0xFF94E4D3),
        VULKANMOD(0xCC660C0C),
        EMBERBIUM(0xFF679BF5),
        SODIUM_ROSE(0xFFE494A5),
        SODIUM_LAVENDER(0xFFAB94E4),
        SODIUM_SPROUT(0xFFCDE494),
        SODIUM_ORCHID(0xFFD394E4),
        SODIUM_WHEAT(0xFFE4D394),
        BLUE(0xFF75AEFF),
        CYAN(0xFF58DCE8),
        MINT(0xFF65DFA9),
        GOLD(0xFFFFD166),
        ORANGE(0xFFFFA45B),
        CORAL(0xFFFF8181),
        WHITE(0xFFFFFFFF);

        public final int argb;

        AccentColor(int argb) {
            this.argb = argb;
        }
    }

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.EnumValue<AccentColor> ACCENT_COLOR;
    public static final ForgeConfigSpec.BooleanValue GUI_ANIMATIONS;
    public static final ForgeConfigSpec.BooleanValue CHUNK_FADE_IN;
    public static final ForgeConfigSpec.BooleanValue MESH_BUFFER_GROWTH_FIX;
    public static final ForgeConfigSpec.BooleanValue RADIX_VERTEX_SORT;
    public static final ForgeConfigSpec.BooleanValue BLOCK_ENTITY_BOX_CACHE;
    public static final ForgeConfigSpec.BooleanValue SPRITE_MARKING_PER_TICK;
    public static final ForgeConfigSpec.BooleanValue BLOCK_TINT_CACHE;
    public static final ForgeConfigSpec.BooleanValue SHADER_SOURCE_CACHE;
    public static final ForgeConfigSpec.BooleanValue OPAQUE_SPRITE_FILL_SKIP;
    public static final ForgeConfigSpec.IntValue SHADOW_UPDATE_INTERVAL;
    public static final ForgeConfigSpec.IntValue CHUNK_UPLOAD_BUDGET_KB;
    public static final ForgeConfigSpec.BooleanValue IDLE_CHUNK_RENDER_BUFFERS_FIX;
    public static final ForgeConfigSpec.BooleanValue GL_SYNC_AND_MEMORY_SAFETY_FIXES;
    public static final ForgeConfigSpec.BooleanValue SKIP_UNCHANGED_RENDER_SECTION_DIRTY;
    public static final ForgeConfigSpec.BooleanValue OCULUS_FRAME_UNIFORM_CACHE;
    public static final ForgeConfigSpec.BooleanValue OCULUS_SHADOW_LOSSLESS_PERF;
    public static final ForgeConfigSpec.BooleanValue OCULUS_SHADER_CACHE_AND_UI_FIXES;
    public static final ForgeConfigSpec.BooleanValue OCULUS_PARALLEL_PROGRAM_LOAD;
    public static final ForgeConfigSpec.BooleanValue OCULUS_FAST_BIOME_SKY_FOG_SAMPLER;
    public static final ForgeConfigSpec.BooleanValue OCULUS_SHADOW_ENTITY_SKIP_ZERO_SKY_LIGHT;
    public static final ForgeConfigSpec.IntValue OCULUS_SHADOW_ENTITY_MIN_TEXELS;
    public static final ForgeConfigSpec.IntValue OCULUS_SHADOW_ENTITY_CULL_MIN_DISTANCE;
    public static final ForgeConfigSpec.BooleanValue FLAT_QUAD_SORTING;
    public static final ForgeConfigSpec.BooleanValue GL_VIEWPORT_CACHE;
    public static final ForgeConfigSpec.BooleanValue SIMPLE_FRUSTUM_UNROLL;
    public static final ForgeConfigSpec.BooleanValue ABOVE_WORLD_OCCLUSION_FIX;
    public static final ForgeConfigSpec.BooleanValue WATERLOGGED_FLUID_CULL_FIX;
    public static final ForgeConfigSpec.BooleanValue LIGHT_SOURCE_AO_FIX;
    public static final ForgeConfigSpec.BooleanValue RENDER_REGION_DRAW_BATCH_CACHE;
    public static final ForgeConfigSpec.BooleanValue SHADOW_PASS_FAST_CULLING;
    public static final ForgeConfigSpec.BooleanValue FAST_FRAME_BUFFER_BLIT;
    public static final ForgeConfigSpec.BooleanValue CHUNK_DISTANCE_SORT;
    public static final ForgeConfigSpec.BooleanValue OCULUS_FLYWHEEL_COMPAT;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        ACCENT_COLOR = builder
            .comment("Accent color for Embeddium's video settings screen.")
            .defineEnum("accent_color", AccentColor.PURPLE);
        GUI_ANIMATIONS = builder
            .comment(
                "Animate Embeddium's video settings screen: hover fades, tick boxes, sliders, tab switches and scrolling.",
                "Ported from the Emberbium fork. Purely cosmetic; disable to get Embeddium's stock widgets back."
            )
            .define("gui_animations", true);
        CHUNK_FADE_IN = builder
            .comment(
                "Newly loaded chunks fade in out of the fog over 0.75s instead of popping in.",
                "Ported from the Emberbium fork. Regions that are not fading render exactly as before.",
                "Has no effect while a shader pack is active."
            )
            .define("chunk_fade_in", true);
        MESH_BUFFER_GROWTH_FIX = builder
            .comment(
                "Fix Embeddium 0.3.31 multiplying the chunk mesh buffer size by the vertex stride twice when it grows.",
                "Without the fix, a dense chunk section that outgrows its initial buffer allocates dozens of times more native memory than it needs."
            )
            .define("mesh_buffer_growth_fix", true);
        RADIX_VERTEX_SORT = builder
            .comment(
                "Sort immediate-mode translucent buffers of 256+ quads with a radix sort instead of a merge sort.",
                "Produces the same order. Only affects layers sorted through the vanilla BufferBuilder, not chunk terrain."
            )
            .define("radix_vertex_sort", true);
        BLOCK_ENTITY_BOX_CACHE = builder
            .comment(
                "Cache the render bounding box of block entities that use the default Forge implementation,",
                "instead of recomputing it from the collision shape for every visible block entity every frame.",
                "Block entities that override getRenderBoundingBox, and blocks with dynamic shapes, are never cached."
            )
            .define("block_entity_box_cache", true);
        SPRITE_MARKING_PER_TICK = builder
            .comment(
                "Mark the animated textures of visible chunk sections as active once per client tick instead of once per frame.",
                "Texture animations only advance on ticks, so the per-frame pass is redundant above 20 fps.",
                "Only takes over while Embeddium's 'Animate Only Visible Textures' is enabled. Ported from the Emberbium fork."
            )
            .define("sprite_marking_per_tick", true);
        BLOCK_TINT_CACHE = builder
            .comment(
                "While meshing a chunk, query a block's vanilla BlockColor once per tint index per model instead of once per quad.",
                "Biome-blended colors (grass, foliage, water) and color providers registered by other mods are never cached."
            )
            .define("block_tint_cache", true);
        SHADER_SOURCE_CACHE = builder
            .comment(
                "Keep each chunk shader source after it is first read instead of reading it again on every renderer reload.",
                "Embeddium reads these files from mod jars through the class loader, which searches every jar each time;",
                "their contents cannot change while the game runs, so the cached text is identical."
            )
            .define("shader_source_cache", true);
        OPAQUE_SPRITE_FILL_SKIP = builder
            .comment(
                "When loading textures with mipmaps enabled, skip Embeddium's transparent pixel color fill for textures that have no fully transparent pixel.",
                "That fill only rewrites fully transparent pixels, so for such textures it computes an average color and then changes nothing;",
                "textures with transparent pixels are still processed exactly as before. Takes effect on the next resource reload."
            )
            .define("opaque_sprite_fill_skip", true);
        SHADOW_UPDATE_INTERVAL = builder
            .comment(
                "With an Oculus shader pack active, render the shadow map once every N frames (1 = every frame).",
                "Skipped frames reuse the previous shadow map, shifted to follow the camera.",
                "Shadows of moving entities and of the sun update at the lower rate.",
                "Packs that clear custom images every frame or use shadow compute shaders always render every frame."
            )
            .defineInRange("shadow_update_interval", 1, 1, 4);
        CHUNK_UPLOAD_BUDGET_KB = builder
            .comment(
                "Upload at most this many KiB of finished chunk meshes per frame; the rest waits for the next frame (0 = no limit, Embeddium's stock behaviour).",
                "Smooths frame time spikes when many chunk sections finish building at once, at the cost of those sections appearing a few frames later.",
                "Block changes made by the player and forced immediate updates are never delayed, and the limit is lifted while more than 64 results are waiting."
            )
            .defineInRange("chunk_upload_budget_kb", 0, 0, 4096);
        IDLE_CHUNK_RENDER_BUFFERS_FIX = builder
            .comment(
                "Fix Embeddium 0.3.31 leaving vanilla ChunkRenderDispatcher idle off-heap chunk buffers allocated on Forge.",
                "Zeroes countRenderBuilders at constructor entry so unused vanilla ChunkBufferBuilderPacks are not allocated. Ported from RetroIris."
            )
            .define("idle_chunk_render_buffers_fix", true);
        GL_SYNC_AND_MEMORY_SAFETY_FIXES = builder
            .comment(
                "Backport Sodium GL fence sync (glClientWaitSync), MappedStagingBuffer fence cleanup on delete,",
                "GlBufferArena capacity overflow guard, atomic NativeBuffer allocation counter, null device resource guard,",
                "missing BakedQuad normal face fallback, and SpriteCoordinateExpander sprite activity marking. Ported from RetroIris."
            )
            .define("gl_sync_and_memory_safety_fixes", true);
        SKIP_UNCHANGED_RENDER_SECTION_DIRTY = builder
            .comment(
                "Avoid marking Embeddium's occlusion graph dirty during uploadChunks when uploaded sections did not change built state, flags, or visibility data.",
                "Ported from RetroIris."
            )
            .define("skip_unchanged_render_section_dirty", true);
        OCULUS_FRAME_UNIFORM_CACHE = builder
            .comment(
                "Cache 14 view-independent Oculus common uniforms once per frame and share them across shadow and main passes.",
                "Ported from RetroIris."
            )
            .define("oculus_frame_uniform_cache", true);
        OCULUS_SHADOW_LOSSLESS_PERF = builder
            .comment(
                "Strictly lossless Oculus shadow pass optimizations: skip enchantment glint overlays in non-voxelized shadow pass,",
                "skip translucent quad sorting during shadow pass when blending is provably disabled, and use FMA in AdvancedShadowCullingFrustum.",
                "Ported from RetroIris."
            )
            .define("oculus_shadow_lossless_perf", true);
        OCULUS_SHADER_CACHE_AND_UI_FIXES = builder
            .comment(
                "Fix Oculus Tri.equals and Parameters AST cache keys, avoid #version regex backtracking, check folder shaderpacks in O(1),",
                "skip blank IdMap property entries, and eliminate duplicate list rendering in ShaderPackScreen. Ported from RetroIris."
            )
            .define("oculus_shader_cache_and_ui_fixes", true);
        OCULUS_PARALLEL_PROGRAM_LOAD = builder
            .comment(
                "Load Oculus ProgramSet shader arrays in parallel using a daemon thread pool with a synchronized IncludeProcessor cache.",
                "Speeds up enabling and switching shaderpacks. Ported from RetroIris."
            )
            .define("oculus_parallel_program_load", true);
        OCULUS_FAST_BIOME_SKY_FOG_SAMPLER = builder
            .comment(
                "Use zero-allocation cubic biome color sampling for sky and fog when Oculus disables Embeddium's sky mixins.",
                "Ported from RetroIris."
            )
            .define("oculus_fast_biome_sky_fog_sampler", true);
        OCULUS_SHADOW_ENTITY_SKIP_ZERO_SKY_LIGHT = builder
            .comment(
                "Cull small and medium entities in completely enclosed zero-skylight spaces during non-voxelized Oculus shadow passes.",
                "Players, bosses, multipart entities, and large entities are never culled. Ported from RetroIris."
            )
            .define("oculus_shadow_entity_skip_zero_sky_light", true);
        OCULUS_SHADOW_ENTITY_MIN_TEXELS = builder
            .comment(
                "Minimum shadow-map texel footprint for distant small entities during orthogonal Oculus shadow passes (0 disables).",
                "Ported from RetroIris."
            )
            .defineInRange("oculus_shadow_entity_min_texels", 2, 0, 8);
        OCULUS_SHADOW_ENTITY_CULL_MIN_DISTANCE = builder
            .comment(
                "Minimum distance in blocks before Oculus shadow entity culling applies.",
                "Ported from RetroIris."
            )
            .defineInRange("oculus_shadow_entity_cull_min_distance", 16, 8, 64);
        FLAT_QUAD_SORTING = builder
            .comment(
                "Use zero-allocation flat float array centroids and reusable sort buffers in vanilla BufferBuilder quad sorting.",
                "Produces the same order as vanilla/Embeddium while reducing GC pressure on translucent particles and entities. Ported from RetroIris."
            )
            .define("flat_quad_sorting", true);
        GL_VIEWPORT_CACHE = builder
            .comment(
                "Cache GlStateManager._viewport calls with automatic invalidation on framebuffer binds.",
                "Ported from RetroIris."
            )
            .define("gl_viewport_cache", true);
        SIMPLE_FRUSTUM_UNROLL = builder
            .comment(
                "Unroll Embeddium SimpleFrustum plane fields into scalars for faster AABB intersection tests.",
                "Ported from RetroIris."
            )
            .define("simple_frustum_unroll", true);
        ABOVE_WORLD_OCCLUSION_FIX = builder
            .comment(
                "Fix Embeddium occlusion culling gaps when looking down from above world build height.",
                "Ported from RetroIris."
            )
            .define("above_world_occlusion_fix", true);
        WATERLOGGED_FLUID_CULL_FIX = builder
            .comment(
                "Fix hidden fluid face culling next to waterlogged blocks in Embeddium's FluidRenderer.",
                "Ported from RetroIris."
            )
            .define("waterlogged_fluid_cull_fix", true);
        LIGHT_SOURCE_AO_FIX = builder
            .comment(
                "Average block light and sky light separately in Embeddium's AoFaceData to fix ambient occlusion and sky light darkening near solid light sources.",
                "Ported from RetroIris."
            )
            .define("light_source_ao_fix", true);
        RENDER_REGION_DRAW_BATCH_CACHE = builder
            .comment(
                "Cache RenderRegion MultiDrawBatch commands separately for main and shadow passes across frames.",
                "Invalidated automatically whenever region geometry, camera culling side, or section visibility changes. Ported from RetroIris."
            )
            .define("render_region_draw_batch_cache", true);
        SHADOW_PASS_FAST_CULLING = builder
            .comment(
                "Use hierarchical region/octant frustum culling, non-empty section bitmasks, and shadow render list caching during Oculus shadow pass,",
                "and skip translucent change checks during shadow pass. Ported from RetroIris."
            )
            .define("shadow_pass_fast_culling", true);
        FAST_FRAME_BUFFER_BLIT = builder
            .comment(
                "Use hardware glBlitFramebuffer in RenderTarget._blitToScreen with automatic fallback for legacy Intel Gen 7.5 and older GL drivers.",
                "Ported from RetroIris."
            )
            .define("fast_frame_buffer_blit", true);
        CHUNK_DISTANCE_SORT = builder
            .comment(
                "Sort visible chunk regions and sections near-to-far by Manhattan distance using counting sort to improve GPU Early-Z.",
                "Ported from RetroIris."
            )
            .define("chunk_distance_sort", true);
        OCULUS_FLYWHEEL_COMPAT = builder
            .comment(
                "Enable built-in Iris & Oculus Flywheel Compat (irisflw:iris_instancing) so Flywheel 1.0+ keeps GPU instancing active with Oculus shader packs.",
                "Ported from Iris & Oculus Flywheel Compat 2.0.3 (MIT). Automatically yields if standalone irisflw is installed."
            )
            .define("oculus_flywheel_compat", true);
        SPEC = builder.build();
    }

    private EmbeddiumPortConfig() {
    }

    public static int accentColor() {
        return (SPEC.isLoaded() ? ACCENT_COLOR.get() : AccentColor.PURPLE).argb;
    }

    public static boolean guiAnimations() {
        return SPEC.isLoaded() && GUI_ANIMATIONS.get();
    }

    public static boolean chunkFadeIn() {
        return SPEC.isLoaded() && CHUNK_FADE_IN.get();
    }

    public static boolean meshBufferGrowthFix() {
        return SPEC.isLoaded() && MESH_BUFFER_GROWTH_FIX.get();
    }

    public static boolean radixVertexSort() {
        return SPEC.isLoaded() && RADIX_VERTEX_SORT.get();
    }

    public static boolean blockEntityBoxCache() {
        return SPEC.isLoaded() && BLOCK_ENTITY_BOX_CACHE.get();
    }

    public static boolean spriteMarkingPerTick() {
        return SPEC.isLoaded() && SPRITE_MARKING_PER_TICK.get();
    }

    public static boolean blockTintCache() {
        return SPEC.isLoaded() && BLOCK_TINT_CACHE.get();
    }

    public static boolean shaderSourceCache() {
        return SPEC.isLoaded() && SHADER_SOURCE_CACHE.get();
    }

    public static boolean opaqueSpriteFillSkip() {
        return SPEC.isLoaded() && OPAQUE_SPRITE_FILL_SKIP.get();
    }

    public static int shadowUpdateInterval() {
        return SPEC.isLoaded() ? SHADOW_UPDATE_INTERVAL.get() : 1;
    }

    public static int chunkUploadBudgetKb() {
        return SPEC.isLoaded() ? CHUNK_UPLOAD_BUDGET_KB.get() : 0;
    }

    public static boolean idleChunkRenderBuffersFix() {
        return !SPEC.isLoaded() || IDLE_CHUNK_RENDER_BUFFERS_FIX.get();
    }

    public static boolean glSyncAndMemorySafetyFixes() {
        return !SPEC.isLoaded() || GL_SYNC_AND_MEMORY_SAFETY_FIXES.get();
    }

    public static boolean skipUnchangedRenderSectionDirty() {
        return SPEC.isLoaded() && SKIP_UNCHANGED_RENDER_SECTION_DIRTY.get();
    }

    public static boolean oculusFrameUniformCache() {
        return SPEC.isLoaded() && OCULUS_FRAME_UNIFORM_CACHE.get();
    }

    public static boolean oculusShadowLosslessPerf() {
        return SPEC.isLoaded() && OCULUS_SHADOW_LOSSLESS_PERF.get();
    }

    public static boolean oculusShaderCacheAndUiFixes() {
        return !SPEC.isLoaded() || OCULUS_SHADER_CACHE_AND_UI_FIXES.get();
    }

    public static boolean oculusParallelProgramLoad() {
        return !SPEC.isLoaded() || OCULUS_PARALLEL_PROGRAM_LOAD.get();
    }

    public static boolean oculusFastBiomeSkyFogSampler() {
        return SPEC.isLoaded() && OCULUS_FAST_BIOME_SKY_FOG_SAMPLER.get();
    }

    public static boolean oculusShadowEntitySkipZeroSkyLight() {
        return SPEC.isLoaded() && OCULUS_SHADOW_ENTITY_SKIP_ZERO_SKY_LIGHT.get();
    }

    public static int oculusShadowEntityMinTexels() {
        return SPEC.isLoaded() ? OCULUS_SHADOW_ENTITY_MIN_TEXELS.get() : 0;
    }

    public static int oculusShadowEntityCullMinDistance() {
        return SPEC.isLoaded() ? OCULUS_SHADOW_ENTITY_CULL_MIN_DISTANCE.get() : 16;
    }

    public static boolean flatQuadSorting() {
        return SPEC.isLoaded() && FLAT_QUAD_SORTING.get();
    }

    public static boolean glViewportCache() {
        return SPEC.isLoaded() && GL_VIEWPORT_CACHE.get();
    }

    public static boolean simpleFrustumUnroll() {
        return SPEC.isLoaded() && SIMPLE_FRUSTUM_UNROLL.get();
    }

    public static boolean aboveWorldOcclusionFix() {
        return SPEC.isLoaded() && ABOVE_WORLD_OCCLUSION_FIX.get();
    }

    public static boolean waterloggedFluidCullFix() {
        return SPEC.isLoaded() && WATERLOGGED_FLUID_CULL_FIX.get();
    }

    public static boolean lightSourceAoFix() {
        return SPEC.isLoaded() && LIGHT_SOURCE_AO_FIX.get();
    }

    public static boolean renderRegionDrawBatchCache() {
        return SPEC.isLoaded() && RENDER_REGION_DRAW_BATCH_CACHE.get();
    }

    public static boolean shadowPassFastCulling() {
        return SPEC.isLoaded() && SHADOW_PASS_FAST_CULLING.get();
    }

    public static boolean fastFrameBufferBlit() {
        return SPEC.isLoaded() && FAST_FRAME_BUFFER_BLIT.get();
    }

    public static boolean chunkDistanceSort() {
        return SPEC.isLoaded() && CHUNK_DISTANCE_SORT.get();
    }

    public static boolean oculusFlywheelCompat() {
        return !SPEC.isLoaded() || OCULUS_FLYWHEEL_COMPAT.get();
    }

    @SuppressWarnings("removal")
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, SPEC, "frmc/frmc-embeddium.toml");
    }
}
