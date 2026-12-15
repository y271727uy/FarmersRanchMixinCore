package com.y271727uy.FRMC.mixin.alexsmobs;

import com.github.alexthe666.alexsmobs.ClientProxy;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.resources.ResourceLocation;

/**
 * Alex's Mobs 的 {@code onBakingCompleted} 对模型表每个键做 {@code key.toString().contains("alexsmobs:ghostly_pickaxe")}，
 * 每个键都新建一个字符串。
 * <p>
 * 资源位置里 ':' 只出现在命名空间之后（模型资源位置是 ns:path#variant），所以只有命名空间以 alexsmobs 结尾、
 * 路径以 ghostly_pickaxe 开头的键才可能包含这个串；其余键返回空串，contains 结果同样为 false。
 */
@Pseudo
@Mixin(value = ClientProxy.class, remap = false)
public abstract class ClientProxyGhostlyPickaxeBakeMixin {
    @WrapOperation(method = "onBakingCompleted", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/resources/ResourceLocation;toString()Ljava/lang/String;"))
    private static String frmc$cheapToString(ResourceLocation key, Operation<String> original) {
        if (key.getNamespace().endsWith("alexsmobs") && key.getPath().startsWith("ghostly_pickaxe")) {
            return original.call(key);
        }
        return "";
    }
}
