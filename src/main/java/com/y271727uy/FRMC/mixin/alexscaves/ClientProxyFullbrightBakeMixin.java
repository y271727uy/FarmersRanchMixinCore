package com.y271727uy.FRMC.mixin.alexscaves;

import com.github.alexmodguy.alexscaves.AlexsCaves;
import com.github.alexmodguy.alexscaves.client.ClientProxy;
import com.y271727uy.FRMC.integration.alexscaves.FullbrightModernFixIntegration;
import com.y271727uy.FRMC.integration.modernfix.LazyModelWrapping;
import net.minecraftforge.client.event.ModelEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Alex's Caves 的 {@code bakeModels} 对模型表里每个键、每条 FULLBRIGHTS 前缀都执行
 * {@code key.toString().startsWith(prefix)}，匹配的键当场取模型包成全亮模型。
 * <ul>
 *     <li>判断改用 {@link FullbrightModernFixIntegration#matches}：结果相同，命名空间不符的键不再拼字符串。</li>
 *     <li>开着 ModernFix 动态资源时，取模型等于当场烘焙；这时顶层模型键交给 {@link FullbrightModernFixIntegration}
 *     在烘焙时按同样条件包装，这里对它们判 false，只处理其余的键。</li>
 * </ul>
 */
@Pseudo
@Mixin(value = ClientProxy.class, remap = false)
public abstract class ClientProxyFullbrightBakeMixin {
    @Shadow
    @Final
    private static List<String> FULLBRIGHTS;

    /** 只在 bakeModels 执行期间（资源重载、单线程）为 true。 */
    @Unique
    private static boolean frmc$lazyTopLevel;

    @Inject(method = "bakeModels", at = @At("HEAD"), require = 0)
    private void frmc$beginBake(ModelEvent.ModifyBakingResult event, CallbackInfo ci) {
        frmc$lazyTopLevel = false;
        if (LazyModelWrapping.isDynamicModelMap(event.getModels())) {
            FullbrightModernFixIntegration.activate(AlexsCaves.CLIENT_CONFIG.emissiveBlockModels.get(), FULLBRIGHTS);
            frmc$lazyTopLevel = true;
        }
    }

    @Inject(method = "bakeModels", at = @At("RETURN"), require = 0)
    private void frmc$endBake(ModelEvent.ModifyBakingResult event, CallbackInfo ci) {
        frmc$lazyTopLevel = false;
    }

    @Inject(method = "lambda$bakeModels$26", at = @At("HEAD"), cancellable = true, require = 0)
    private static void frmc$filterKeys(ResourceLocation key, String prefix, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(!(frmc$lazyTopLevel && FullbrightModernFixIntegration.handles(key))
                && FullbrightModernFixIntegration.matches(key, prefix));
    }
}
