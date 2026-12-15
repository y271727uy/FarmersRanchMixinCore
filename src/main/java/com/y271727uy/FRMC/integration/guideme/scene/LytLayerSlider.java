package com.y271727uy.FRMC.integration.guideme.scene;

import guideme.document.LytRect;
import guideme.document.block.LytBlock;
import guideme.document.interaction.GuideTooltip;
import guideme.document.interaction.InteractiveElement;
import guideme.document.interaction.TextTooltip;
import guideme.layout.LayoutContext;
import guideme.render.RenderContext;
import guideme.ui.GuideUiHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.util.List;
import java.util.Optional;

/**
 * 场景工具栏里的竖向分层滑条：最上面一格是“全部”，往下依次是从高到低的各层。
 * 左键点击或拖动切换，右键回到全部。
 */
public final class LytLayerSlider extends LytBlock implements InteractiveElement {
    private static final int WIDTH = 16;
    private static final int STEP = 6;
    private static final int MIN_TRACK = 48;
    private static final int MAX_TRACK = 96;
    private static final int INSET = 4;
    private static final int LABEL_HEIGHT = 10;

    private final SceneExtrasState state;
    private boolean dragging;
    private boolean hovered;

    public LytLayerSlider(SceneExtrasState state) {
        this.state = state;
        setMarginTop(4);
    }

    private int positions() {
        return state.layers().length;
    }

    private int trackHeight() {
        return Math.max(MIN_TRACK, Math.min(MAX_TRACK, INSET * 2 + positions() * STEP));
    }

    @Override
    protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
        return new LytRect(x, y, WIDTH, trackHeight() + LABEL_HEIGHT);
    }

    @Override
    protected void onLayoutMoved(int deltaX, int deltaY) {
    }

    private int trackTop() {
        return bounds.y() + INSET;
    }

    private int trackBottom() {
        return bounds.y() + trackHeight() - INSET;
    }

    /** 位置 0 为全部，1..N 对应 layers()[0..N-1]。 */
    private int positionY(int index) {
        int n = Math.max(1, positions());
        return trackTop() + Math.round((trackBottom() - trackTop()) * (float) index / n);
    }

    private int currentIndex() {
        int visible = state.visibleLayer();
        if (visible == SceneLevelLayers.ALL) {
            return 0;
        }
        int[] ys = state.layers();
        for (int i = 0; i < ys.length; i++) {
            if (ys[i] == visible) {
                return i + 1;
            }
        }
        return 0;
    }

    private void selectAt(int mouseY) {
        int n = positions();
        float t = (mouseY - trackTop()) / (float) Math.max(1, trackBottom() - trackTop());
        int index = Math.max(0, Math.min(n, Math.round(t * n)));
        state.setVisibleLayer(index == 0 ? SceneLevelLayers.ALL : state.layers()[index - 1]);
    }

    @Override
    public void renderBatch(RenderContext context, MultiBufferSource buffers) {
    }

    @Override
    public void render(RenderContext context) {
        GuiGraphics graphics = context.guiGraphics();
        int cx = bounds.x() + WIDTH / 2;
        int top = trackTop();
        int bottom = trackBottom();

        graphics.fill(cx - 1, top, cx + 1, bottom, 0xFF4A4F59);
        int n = positions();
        if ((bottom - top) / Math.max(1, n) >= 3) {
            for (int i = 1; i <= n; i++) {
                int y = positionY(i);
                graphics.fill(cx - 2, y, cx + 2, y + 1, 0xFF6B7280);
            }
        }
        graphics.fill(cx - 3, top, cx + 3, top + 1, 0xFF9AA1AD);

        int knobY = positionY(currentIndex());
        int knob = dragging || hovered ? 0xFFFFFFFF : 0xFFD2D2D2;
        graphics.fill(cx - 5, knobY - 2, cx + 5, knobY + 2, 0xFF000000);
        graphics.fill(cx - 4, knobY - 1, cx + 4, knobY + 1, knob);

        Font font = Minecraft.getInstance().font;
        int visible = state.visibleLayer();
        String label = visible == SceneLevelLayers.ALL
                ? Component.translatable("frmc.guideme.scene.layer_all_short").getString()
                : String.valueOf(state.layerNumber(visible));
        int labelY = bounds.y() + trackHeight() + 1;
        graphics.drawString(font, label, cx - font.width(label) / 2, labelY, 0xFFD2D2D2, false);
    }

    @Override
    public boolean mouseClicked(GuideUiHost screen, int x, int y, int button) {
        if (button == 1) {
            state.setVisibleLayer(SceneLevelLayers.ALL);
            return true;
        }
        if (button != 0) {
            return false;
        }
        dragging = true;
        screen.captureMouse(this);
        selectAt(y);
        return true;
    }

    @Override
    public boolean mouseMoved(GuideUiHost screen, int x, int y) {
        hovered = bounds.contains(x, y);
        if (dragging) {
            selectAt(y);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(GuideUiHost screen, int x, int y, int button) {
        if (dragging && button == 0) {
            dragging = false;
            screen.releaseMouseCapture(this);
            return true;
        }
        return false;
    }

    @Override
    public void mouseCaptureLost() {
        dragging = false;
    }

    @Override
    public void onMouseLeave() {
        hovered = false;
    }

    @Override
    public Optional<GuideTooltip> getTooltip(float x, float y) {
        int visible = state.visibleLayer();
        Component title = visible == SceneLevelLayers.ALL
                ? Component.translatable("frmc.guideme.scene.layer_all")
                : Component.translatable("frmc.guideme.scene.layer",
                state.layerNumber(visible), positions(), visible);
        Component hint = Component.translatable("frmc.guideme.scene.layer_hint")
                .withStyle(s -> s.withColor(TextColor.fromRgb(0xAAAAAA)));
        return Optional.of(new TextTooltip(List.of(title, hint)));
    }
}
