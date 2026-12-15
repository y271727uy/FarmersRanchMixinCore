package com.y271727uy.FRMC.mixin.guideme;

import com.y271727uy.FRMC.integration.guideme.GuideMeExtras;
import guideme.extensions.ExtensionCollection;
import guideme.extensions.ExtensionPoint;
import guideme.internal.extensions.DefaultExtensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/**
 * GuideME 为每本指南（包括数据驱动指南）组装默认扩展时，追加 FRMC 的额外标签。
 * 只在末尾追加，不改动 GuideME 自带扩展；指南禁用某个扩展点时同样跳过。
 */
@Pseudo
@Mixin(value = DefaultExtensions.class, remap = false)
public abstract class DefaultExtensionsMixin {
    @Inject(method = "addAll", at = @At("TAIL"))
    private static void frmc$addGuideMeExtras(ExtensionCollection.Builder builder,
                                              Set<ExtensionPoint<?>> disabledExtensionPoints,
                                              CallbackInfo ci) {
        GuideMeExtras.register(builder, disabledExtensionPoints);
    }
}
