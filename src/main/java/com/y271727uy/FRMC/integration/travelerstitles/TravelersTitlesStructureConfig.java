package com.y271727uy.FRMC.integration.travelerstitles;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

import java.util.List;

/** Client config for FRMC's Traveler's Titles structure titles (level-3 title slot). */
public final class TravelersTitlesStructureConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.IntValue FADE_IN;
    public static final ForgeConfigSpec.IntValue DISPLAY;
    public static final ForgeConfigSpec.IntValue FADE_OUT;
    public static final ForgeConfigSpec.IntValue COOLDOWN;
    public static final ForgeConfigSpec.IntValue RECENT_CACHE_SIZE;
    public static final ForgeConfigSpec.ConfigValue<String> TEXT_COLOR;
    public static final ForgeConfigSpec.DoubleValue TEXT_SIZE;
    public static final ForgeConfigSpec.BooleanValue SHADOW;
    public static final ForgeConfigSpec.IntValue X_OFFSET;
    public static final ForgeConfigSpec.IntValue Y_OFFSET;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> BLACKLIST;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment(
                "Structure titles shown through Traveler's Titles when you enter a structure.",
                "They use the level-3 slot (the smaller line below the biome/waystone title).",
                "A structure only gets a title when the language key travelerstitles.structure.<namespace>.<path>",
                "exists ('/' in the path becomes '.'); if it does not, the last path segment is tried, so",
                "travelerstitles.structure.ctov.village_plains covers ctov:small/village_plains and ctov:large/village_plains.",
                "An optional '<key>.color' entry sets the RGB color, like Traveler's Titles biome titles.",
                "Requires FRMC on the server too (it detects the structure there).")
                .push("structure_titles");
        ENABLED = builder.define("enabled", true);
        FADE_IN = builder.comment("Fade-in time in ticks.").defineInRange("fade_in_ticks", 10, 0, 200);
        DISPLAY = builder.comment("Display time in ticks.").defineInRange("display_ticks", 50, 1, 600);
        FADE_OUT = builder.comment("Fade-out time in ticks.").defineInRange("fade_out_ticks", 10, 0, 200);
        COOLDOWN = builder.comment("Minimum ticks between two structure titles.").defineInRange("cooldown_ticks", 60, 0, 1200);
        RECENT_CACHE_SIZE = builder
                .comment("How many recently entered structures (each individual structure, not each type) are remembered",
                        "so walking in and out of the same one does not repeat its title.")
                .defineInRange("recent_structures_saved", 3, 0, 32);
        TEXT_COLOR = builder.comment("Default RGB text color.").define("text_color", "ffffff");
        TEXT_SIZE = builder.comment("Text scale. Traveler's Titles uses 3.0 for dimensions and 2.1 for biomes.")
                .defineInRange("text_size", 1.3, 0.5, 5.0);
        SHADOW = builder.define("text_shadow", true);
        X_OFFSET = builder.comment("Horizontal offset from the screen center, in scaled units.")
                .defineInRange("text_x_offset", 0, -1000, 1000);
        Y_OFFSET = builder.comment("Vertical offset from the screen center, in scaled units.",
                        "-35 at size 1.3 sits right below the biome title.")
                .defineInRange("text_y_offset", -35, -1000, 1000);
        BLACKLIST = builder.comment("Structure ids that never show a title, e.g. [\"minecraft:village_plains\"].")
                .defineListAllowEmpty(List.of("blacklist"), List::<String>of, o -> o instanceof String);
        builder.pop();
        SPEC = builder.build();
    }

    private TravelersTitlesStructureConfig() {
    }

    public static boolean enabled() {
        return SPEC.isLoaded() && ENABLED.get();
    }

    @SuppressWarnings("removal")
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, SPEC, "frmc/frmc-travelers-titles.toml");
    }
}
