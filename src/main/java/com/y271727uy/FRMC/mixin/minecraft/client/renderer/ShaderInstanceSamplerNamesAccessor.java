package com.y271727uy.FRMC.mixin.minecraft.client.renderer;

import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** 读取着色器声明的采样器名（只读）。 */
@Mixin(ShaderInstance.class)
public interface ShaderInstanceSamplerNamesAccessor {
    @Accessor("samplerNames")
    List<String> frmc$getSamplerNames();
}
