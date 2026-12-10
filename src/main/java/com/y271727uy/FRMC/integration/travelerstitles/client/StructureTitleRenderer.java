package com.y271727uy.FRMC.integration.travelerstitles.client;

import com.y271727uy.FRMC.integration.travelerstitles.TravelersTitlesStructureConfig;
import com.yungnickyoung.minecraft.travelerstitles.render.TitleRenderer;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Level-3 title line, drawn with Traveler's Titles' own renderer so fades, shadow and centering match its
 * dimension and biome titles.
 */
final class StructureTitleRenderer extends TitleRenderer<StructureTitleClient.StructureKey> {
    StructureTitleRenderer() {
        super(3, true, 10, 50, 10, "ffffff", true, 1.3, 0, -35, true);
        applyConfig();
    }

    /** Re-reads the config; called before each title so edits apply without a restart. */
    void applyConfig() {
        this.maxRecentListSize = TravelersTitlesStructureConfig.RECENT_CACHE_SIZE.get();
        this.titleFadeInTicks = TravelersTitlesStructureConfig.FADE_IN.get();
        this.titleDisplayTime = TravelersTitlesStructureConfig.DISPLAY.get();
        this.titleFadeOutTicks = TravelersTitlesStructureConfig.FADE_OUT.get();
        this.titleDefaultTextColor = TravelersTitlesStructureConfig.TEXT_COLOR.get();
        this.showTextShadow = TravelersTitlesStructureConfig.SHADOW.get();
        this.titleTextSize = TravelersTitlesStructureConfig.TEXT_SIZE.get().floatValue();
        this.titleXOffset = TravelersTitlesStructureConfig.X_OFFSET.get();
        this.titleYOffset = TravelersTitlesStructureConfig.Y_OFFSET.get();
        this.isTextCentered = true;
        while (this.recentEntries.size() > this.maxRecentListSize) {
            this.recentEntries.removeFirst();
        }
    }

    /** Traveler's Titles puts the backdrop at a fixed y of -10; put it behind this line instead. */
    @Override
    protected void drawBackdrop(GuiGraphics guiGraphics, int yOffset, int width, int color) {
        super.drawBackdrop(guiGraphics, this.titleYOffset, width, color);
    }
}
