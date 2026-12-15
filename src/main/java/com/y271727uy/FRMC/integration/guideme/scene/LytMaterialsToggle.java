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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Optional;

/**
 * 场景工具栏里开关材料清单的按钮，图标为箱子。
 */
public final class LytMaterialsToggle extends LytBlock implements InteractiveElement {
    private static final int SIZE = 16;
    private static final ItemStack ICON = new ItemStack(Items.CHEST);

    private final SceneExtrasState state;
    private boolean hovered;

    public LytMaterialsToggle(SceneExtrasState state) {
        this.state = state;
        setMarginTop(4);
    }

    @Override
    protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
        return new LytRect(x, y, SIZE, SIZE);
    }

    @Override
    protected void onLayoutMoved(int deltaX, int deltaY) {
    }

    @Override
    public void renderBatch(RenderContext context, MultiBufferSource buffers) {
    }

    @Override
    public void render(RenderContext context) {
        GuiGraphics graphics = context.guiGraphics();
        int x = bounds.x();
        int y = bounds.y();
        if (state.materialsShown()) {
            graphics.fill(x, y, x + SIZE, y + SIZE, 0x60FFFFFF);
        } else if (hovered) {
            graphics.fill(x, y, x + SIZE, y + SIZE, 0x30FFFFFF);
        }
        graphics.renderItem(ICON, x, y);
    }

    @Override
    public boolean mouseClicked(GuideUiHost screen, int x, int y, int button) {
        if (button != 0) {
            return false;
        }
        state.toggleMaterials();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        return true;
    }

    @Override
    public boolean mouseMoved(GuideUiHost screen, int x, int y) {
        hovered = bounds.contains(x, y);
        return false;
    }

    @Override
    public void onMouseLeave() {
        hovered = false;
    }

    @Override
    public Optional<GuideTooltip> getTooltip(float x, float y) {
        return Optional.of(new TextTooltip(List.of(Component.translatable(state.materialsShown()
                ? "frmc.guideme.scene.materials_hide" : "frmc.guideme.scene.materials_show"))));
    }
}
