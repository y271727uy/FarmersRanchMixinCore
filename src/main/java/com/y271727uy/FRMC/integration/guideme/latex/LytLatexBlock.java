package com.y271727uy.FRMC.integration.guideme.latex;

import com.y271727uy.FRMC.capability.guidemeextras.latex.LatexRasterizer;
import com.y271727uy.FRMC.capability.guidemeextras.latex.LatexRenderer;
import guideme.color.ColorValue;
import guideme.document.LytRect;
import guideme.document.block.LytBlock;
import guideme.document.interaction.GuideTooltip;
import guideme.document.interaction.InteractiveElement;
import guideme.layout.LayoutContext;
import guideme.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import javax.annotation.Nullable;

import java.util.Optional;

/**
 * LaTeX 公式块。
 * <ul>
 * <li>行内：公式的数学基线对齐到正文基线；比一行高的公式（分数等）向下撑高该行，
 * 因为 GuideME 的行布局把行内元素一律顶端对齐。</li>
 * <li>独立：在可用宽度内水平居中。</li>
 * </ul>
 */
public final class LytLatexBlock extends LytBlock implements InteractiveElement {
    /** Minecraft 默认字体基线在行顶下方 7 像素（行高 9）。 */
    private static final int TEXT_ASCENT = 7;

    private final String formula;
    private final ColorValue color;
    private final float scale;
    private final boolean display;
    @Nullable
    private final GuideTooltip tooltip;

    private int formulaWidth;
    private int formulaHeight;
    private int drawOffsetX;
    private int drawOffsetY;

    public LytLatexBlock(String formula, ColorValue color, float scale, boolean display, @Nullable GuideTooltip tooltip) {
        this.formula = formula;
        this.color = color;
        this.scale = scale;
        this.display = display;
        this.tooltip = tooltip;
    }

    @Override
    protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
        LatexRenderer.Layout layout;
        try {
            layout = LatexRenderer.layout(formula, Minecraft.getInstance().font.lineHeight, scale);
        } catch (LatexRasterizer.LatexException e) {
            formulaWidth = 0;
            formulaHeight = 0;
            return new LytRect(x, y, 0, 0);
        }
        formulaWidth = layout.width();
        formulaHeight = layout.height();
        if (display) {
            drawOffsetX = Math.max(0, (availableWidth - formulaWidth) / 2);
            drawOffsetY = 0;
            return new LytRect(x, y, Math.max(availableWidth, formulaWidth), formulaHeight);
        }
        drawOffsetX = 0;
        drawOffsetY = Math.max(0, TEXT_ASCENT - layout.baselineOffset());
        return new LytRect(x, y, formulaWidth, drawOffsetY + formulaHeight);
    }

    @Override
    protected void onLayoutMoved(int deltaX, int deltaY) {
    }

    @Override
    public void renderBatch(RenderContext context, MultiBufferSource buffers) {
    }

    @Override
    public void render(RenderContext context) {
        if (formulaWidth <= 0 || formulaHeight <= 0) {
            return;
        }
        LatexRenderer.draw(context.poseStack(), formula,
                bounds.x() + drawOffsetX, bounds.y() + drawOffsetY,
                formulaWidth, formulaHeight, context.resolveColor(color));
    }

    @Override
    public Optional<GuideTooltip> getTooltip(float x, float y) {
        return Optional.ofNullable(tooltip);
    }
}
