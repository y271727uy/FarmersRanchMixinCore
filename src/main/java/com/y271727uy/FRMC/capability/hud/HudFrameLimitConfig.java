package com.y271727uy.FRMC.capability.hud;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/** HUD 限帧的客户端配置。 */
public final class HudFrameLimitConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue HUD_MAX_FPS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        HUD_MAX_FPS = builder
                .comment(
                        "Redraw the in-game HUD (hotbar, health, chat, minimap and other overlays) at most this many times",
                        "per second; other frames reuse the last HUD image. Saves the HUD's cost when the game runs faster",
                        "than this. The crosshair, vignette, pumpkin, frost, portal and spyglass overlays still draw every",
                        "frame because they blend with the world. Bypassed while the F3 screen is shown or an Oculus/Iris",
                        "shader pack is active. 0 disables (vanilla: every frame)."
                )
                .defineInRange("hud_max_fps", 0, 0, 240);
        SPEC = builder.build();
    }

    private HudFrameLimitConfig() {
    }

    public static int maxFps() {
        return SPEC.isLoaded() ? HUD_MAX_FPS.get() : 0;
    }

    @SuppressWarnings("removal")
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, SPEC, "frmc/frmc-hud.toml");
    }
}
