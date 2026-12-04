package com.y271727uy.FRMC.integration.stellarview;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/** Client config for FRMC's Stellar View sky optimizations. */
public final class StellarViewRenderConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue BATCH_SKY_OBJECTS;
    public static final ForgeConfigSpec.BooleanValue SKY_DIAGNOSTICS;
    public static final ForgeConfigSpec.BooleanValue CULL_OFFSCREEN_STARS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        BATCH_SKY_OBJECTS = builder
                .comment(
                        "Stellar View draws every texture layer of every planet, moon, star and nebula as its own draw",
                        "call (about 200 per frame with the built-in sky). This packs their textures into one atlas and",
                        "submits runs of them as a single draw, in the same order, so the sky looks the same.",
                        "Turned off automatically while an Oculus/Iris shader pack is active."
                )
                .define("batch_sky_objects", true);
        CULL_OFFSCREEN_STARS = builder
                .comment(
                        "Stellar View submits every star of a star field in one instanced draw, so the GPU runs the star",
                        "vertex shader for stars behind you too. This sorts each star buffer by direction into cells and",
                        "only draws the cells inside the view. Applies to star buffers built after it is enabled (re-join",
                        "the world after changing it). Turned off automatically while an Oculus/Iris shader pack is active.",
                        "Off by default: it saves GPU time but adds CPU time on some drivers; measure before enabling."
                )
                .define("cull_offscreen_stars", false);
        SKY_DIAGNOSTICS = builder
                .comment(
                        "Diagnostics: every 10 seconds, log how long the Stellar View sky takes per frame on the CPU and on",
                        "the GPU (timer queries), split into stars, dust clouds and textured objects, plus instance counts.",
                        "Leave off for normal play."
                )
                .define("sky_diagnostics", false);
        SPEC = builder.build();
    }

    private StellarViewRenderConfig() {
    }

    public static boolean batchSkyObjects() {
        return SPEC.isLoaded() && BATCH_SKY_OBJECTS.get();
    }

    public static boolean cullOffscreenStars() {
        return SPEC.isLoaded() && CULL_OFFSCREEN_STARS.get();
    }

    public static boolean skyDiagnostics() {
        return SPEC.isLoaded() && SKY_DIAGNOSTICS.get();
    }

    @SuppressWarnings("removal")
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, SPEC, "frmc/frmc-stellar-view-render.toml");
    }
}
