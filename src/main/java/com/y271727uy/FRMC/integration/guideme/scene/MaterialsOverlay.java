package com.y271727uy.FRMC.integration.guideme.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import guideme.document.LytRect;
import guideme.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 在场景视口左上角画材料清单：标题一行，之后每行“图标 数量 × 名称”。
 * 放不下时最后一行改成“还有 N 种”。
 */
public final class MaterialsOverlay {
    private static final int MARGIN = 3;
    private static final int PAD = 3;
    private static final int ROW = 10;
    private static final int ICON = 8;
    private static final int BACKGROUND = 0xC0101418;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int TEXT_COLOR = 0xFFD2D2D2;

    private MaterialsOverlay() {
    }

    public static void render(RenderContext context, LytRect viewport, SceneExtrasState state) {
        if (!state.materialsShown()) {
            return;
        }
        List<SceneMaterials.Entry> entries = state.materials();
        Font font = Minecraft.getInstance().font;
        GuiGraphics graphics = context.guiGraphics();

        int total = 0;
        for (SceneMaterials.Entry entry : entries) {
            total += entry.count();
        }
        int visible = state.visibleLayer();
        String title = (visible == SceneLevelLayers.ALL
                ? Component.translatable("frmc.guideme.scene.materials_all", total)
                : Component.translatable("frmc.guideme.scene.materials_layer", state.layerNumber(visible), total))
                .getString();

        int maxWidth = viewport.width() - MARGIN * 2;
        int maxRows = (viewport.height() - MARGIN * 2 - PAD * 2 - ROW) / ROW;
        if (maxWidth < 40 || maxRows < 1) {
            return;
        }
        int shown = entries.size();
        String more = null;
        if (shown > maxRows) {
            shown = maxRows - 1;
            more = Component.translatable("frmc.guideme.scene.materials_more", entries.size() - shown).getString();
        }

        String[] lines = new String[shown];
        int width = font.width(title);
        for (int i = 0; i < shown; i++) {
            SceneMaterials.Entry entry = entries.get(i);
            lines[i] = entry.count() + " × " + entry.name().getString();
            width = Math.max(width, ICON + 2 + font.width(lines[i]));
        }
        if (more != null) {
            width = Math.max(width, font.width(more));
        }
        width = Math.min(width + PAD * 2, maxWidth);
        int rows = 1 + shown + (more != null ? 1 : 0);
        int height = rows * ROW + PAD * 2;

        int x = viewport.x() + MARGIN;
        int y = viewport.y() + MARGIN;
        graphics.fill(x, y, x + width, y + height, BACKGROUND);

        int textWidth = width - PAD * 2;
        int rowY = y + PAD;
        graphics.drawString(font, font.plainSubstrByWidth(title, textWidth), x + PAD, rowY + 1, TITLE_COLOR, false);
        rowY += ROW;
        PoseStack pose = graphics.pose();
        for (int i = 0; i < shown; i++) {
            SceneMaterials.Entry entry = entries.get(i);
            if (!entry.icon().isEmpty()) {
                pose.pushPose();
                pose.translate(x + PAD, rowY + 1, 0);
                pose.scale(0.5F, 0.5F, 1.0F);
                graphics.renderItem(entry.icon(), 0, 0);
                pose.popPose();
            }
            String line = font.plainSubstrByWidth(lines[i], textWidth - ICON - 2);
            graphics.drawString(font, line, x + PAD + ICON + 2, rowY + 1, TEXT_COLOR, false);
            rowY += ROW;
        }
        if (more != null) {
            graphics.drawString(font, font.plainSubstrByWidth(more, textWidth), x + PAD, rowY + 1, TEXT_COLOR, false);
        }
    }
}
