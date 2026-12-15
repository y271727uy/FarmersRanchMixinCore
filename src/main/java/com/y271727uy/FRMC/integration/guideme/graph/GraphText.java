package com.y271727uy.FRMC.integration.guideme.graph;

import com.y271727uy.FRMC.capability.guidemeextras.latex.LatexRasterizer;
import com.y271727uy.FRMC.capability.guidemeextras.latex.LatexRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * 图表标题、坐标轴标题这类单行文字，支持用 {@code $$...$$} 嵌入 LaTeX。
 * 无法解析的公式按原文（带 $$）显示。
 */
final class GraphText {
    private final List<Segment> segments;
    private final int width;
    private final int height;

    private record Segment(String text, LatexRenderer.Layout formula) {
    }

    GraphText(String source) {
        Font font = Minecraft.getInstance().font;
        List<Segment> parts = new ArrayList<>();
        String[] pieces = source.split("\\$\\$", -1);
        boolean balanced = pieces.length % 2 == 1;
        int w = 0;
        int h = font.lineHeight;
        for (int i = 0; i < pieces.length; i++) {
            String piece = pieces[i];
            boolean formula = balanced && i % 2 == 1;
            if (!formula) {
                String text = balanced || i == 0 ? piece : "$$" + piece;
                if (!text.isEmpty()) {
                    parts.add(new Segment(text, null));
                    w += font.width(text);
                }
                continue;
            }
            try {
                LatexRenderer.Layout layout = LatexRenderer.layout(piece, font.lineHeight, 1f);
                parts.add(new Segment(piece, layout));
                w += layout.width();
                h = Math.max(h, layout.height());
            } catch (LatexRasterizer.LatexException e) {
                String text = "$$" + piece + "$$";
                parts.add(new Segment(text, null));
                w += font.width(text);
            }
        }
        this.segments = parts;
        this.width = w;
        this.height = h;
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    /** 片段在本行高度内垂直居中绘制。 */
    void draw(GuiGraphics graphics, int x, int y, int argb) {
        Font font = Minecraft.getInstance().font;
        int cursor = x;
        for (Segment segment : segments) {
            if (segment.formula() == null) {
                graphics.drawString(font, segment.text(), cursor, y + (height - font.lineHeight) / 2, argb, false);
                cursor += font.width(segment.text());
            } else {
                LatexRenderer.Layout layout = segment.formula();
                LatexRenderer.draw(graphics.pose(), segment.text(), cursor, y + (height - layout.height()) / 2f,
                        layout.width(), layout.height(), argb);
                cursor += layout.width();
            }
        }
    }
}
