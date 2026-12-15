package com.y271727uy.FRMC.mixin.displaydelight;

import com.y271727uy.FRMC.integration.displaydelight.PlateHidingModernFixIntegration;
import com.y271727uy.FRMC.integration.modernfix.LazyModelWrapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Display Delight 在 {@code ModelEvent.ModifyBakingResult} 里对整张模型表做 {@code replaceAll}，
 * 只为把自己命名空间（displaydelight）的模型包一层。函数对其他键原样返回模型，所以只处理自己的键结果完全相同。
 * <p>
 * 开着 ModernFix 动态资源时，{@code replaceAll} 会取出每个键的值，等于把所有模型都烘焙一遍（ModernFix 也会对此报警告）。
 * 这时顶层模型键交给 {@link PlateHidingModernFixIntegration} 在烘焙时用同一个函数包装，这里只处理其余的键；
 * 不是动态表时这里处理全部自己的键。
 */
@Pseudo
@Mixin(targets = "com.jkvin114.displaydelight.client.renderer.ClientEvents", remap = false)
public abstract class ClientEventsModelBakingMixin {
    @Redirect(method = "modifyBakingResult", require = 0,
            at = @At(value = "INVOKE", target = "Ljava/util/Map;replaceAll(Ljava/util/function/BiFunction;)V"))
    private static void frmc$replaceOwnModelsOnly(Map<ResourceLocation, Object> models,
                                                  BiFunction<? super ResourceLocation, Object, Object> function) {
        boolean lazy = LazyModelWrapping.isDynamicModelMap(models);
        if (lazy) {
            PlateHidingModernFixIntegration.activate(function);
        }
        List<ResourceLocation> own = new ArrayList<>();
        for (ResourceLocation id : models.keySet()) {
            if (PlateHidingModernFixIntegration.NAMESPACE.equals(id.getNamespace())
                    && !(lazy && PlateHidingModernFixIntegration.handles(id))) {
                own.add(id);
            }
        }
        for (ResourceLocation id : own) {
            models.put(id, function.apply(id, models.get(id)));
        }
    }
}
