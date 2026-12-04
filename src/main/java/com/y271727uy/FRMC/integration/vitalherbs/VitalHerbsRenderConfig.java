package com.y271727uy.FRMC.integration.vitalherbs;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/** Client config for the Vital Herbs render-procedure scan radius. */
public final class VitalHerbsRenderConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue SCAN_RADIUS_CHUNKS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        SCAN_RADIUS_CHUNKS = builder
                .comment(
                        "Vital Herbs draws the items and text on its oil extractor, herb bath and incense burner by",
                        "scanning every block entity in every chunk within your render distance, every frame, once per",
                        "block type. This caps that scan radius (in chunks); blocks farther away do not get those",
                        "overlays drawn. 0 = use the full render distance (Vital Herbs' own behaviour)."
                )
                .defineInRange("scan_radius_chunks", 4, 0, 32);
        SPEC = builder.build();
    }

    private VitalHerbsRenderConfig() {
    }

    /** The radius to scan, given the render distance Vital Herbs asked for. */
    public static int scanRadius(int renderDistance) {
        if (!SPEC.isLoaded()) {
            return renderDistance;
        }
        int cap = SCAN_RADIUS_CHUNKS.get();
        return cap <= 0 ? renderDistance : Math.min(renderDistance, cap);
    }

    @SuppressWarnings("removal")
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, SPEC, "frmc/frmc-vital-herbs-render.toml");
    }
}
