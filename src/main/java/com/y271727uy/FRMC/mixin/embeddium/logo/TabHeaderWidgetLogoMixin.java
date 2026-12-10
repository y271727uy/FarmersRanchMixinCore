package com.y271727uy.FRMC.mixin.embeddium.logo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.jellysquid.mods.sodium.client.util.Dim2i;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.embeddedt.embeddium.gui.frame.tab.TabHeaderWidget;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 视频设置侧边栏的 mod 图标可由资源覆盖：{@code assets/embeddium/config_logo/<modid>.png}（应为正方形）。
 *
 * <p>Embeddium 原本只读 mod jar 里 mods.toml 声明的 logoFile，不是正方形就报错并显示问号。存在覆盖图时
 * 让它把这个 mod 当成“已出错”从而跳过 jar 读取，构造结束后再把图标指向覆盖图；纹理由 TextureManager
 * 从资源包按需加载，任何 mod / 资源包 / KubeJS 都能提供。没有覆盖图时完全走原逻辑。
 */
@Mixin(value = TabHeaderWidget.class, remap = false)
public abstract class TabHeaderWidgetLogoMixin {
    @Shadow @Final @Mutable private ResourceLocation logoTexture;

    @Unique private ResourceLocation frmc$logoOverride;

    @ModifyExpressionValue(
        method = "<init>",
        at = @At(value = "INVOKE", target = "Ljava/util/Set;contains(Ljava/lang/Object;)Z", ordinal = 0))
    private boolean frmc$skipJarLogo(boolean errored, Dim2i dim, String modId) {
        if (errored || modId == null) {
            return errored;
        }
        ResourceLocation override = new ResourceLocation("embeddium", "config_logo/" + modId + ".png");
        if (Minecraft.getInstance().getResourceManager().getResource(override).isPresent()) {
            frmc$logoOverride = override;
            return true;
        }
        return false;
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void frmc$applyLogoOverride(CallbackInfo ci) {
        if (frmc$logoOverride != null) {
            logoTexture = frmc$logoOverride;
        }
    }
}
