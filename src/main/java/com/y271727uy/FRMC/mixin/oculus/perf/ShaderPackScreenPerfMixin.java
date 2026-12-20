package com.y271727uy.FRMC.mixin.oculus.perf;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import net.irisshaders.iris.gui.element.ShaderPackOptionList;
import net.irisshaders.iris.gui.element.ShaderPackSelectionList;
import net.irisshaders.iris.gui.screen.ShaderPackScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ShaderPackScreen.class)
public abstract class ShaderPackScreenPerfMixin extends Screen {
    protected ShaderPackScreenPerfMixin(Component title) {
        super(title);
    }

    @WrapWithCondition(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/irisshaders/iris/gui/element/ShaderPackOptionList;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"
        ),
        require = 0
    )
    private boolean frmc$skipDuplicateOptionListRender(
        ShaderPackOptionList list,
        GuiGraphics graphics,
        int mouseX,
        int mouseY,
        float partialTick
    ) {
        return !EmbeddiumPortConfig.oculusShaderCacheAndUiFixes() || !this.renderables.contains(list);
    }

    @WrapWithCondition(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/irisshaders/iris/gui/element/ShaderPackSelectionList;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"
        ),
        require = 0
    )
    private boolean frmc$skipDuplicateSelectionListRender(
        ShaderPackSelectionList list,
        GuiGraphics graphics,
        int mouseX,
        int mouseY,
        float partialTick
    ) {
        return !EmbeddiumPortConfig.oculusShaderCacheAndUiFixes() || !this.renderables.contains(list);
    }
}
