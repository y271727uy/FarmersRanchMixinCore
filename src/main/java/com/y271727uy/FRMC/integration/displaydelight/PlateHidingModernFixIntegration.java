package com.y271727uy.FRMC.integration.displaydelight;

import com.y271727uy.FRMC.integration.modernfix.LazyModelWrapping;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import org.embeddedt.modernfix.api.entrypoint.ModernFixClientIntegration;

import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Display Delight 把自己命名空间的模型包成 PlateHidingBakedModel；这里在 ModernFix 烘焙顶层模型
 * （{@link ModelResourceLocation}）时，用 Display Delight 自己的那个包装函数包装，结果与原来相同。
 * 非顶层位置（子模型）不碰，避免重复包装。
 */
public final class PlateHidingModernFixIntegration implements ModernFixClientIntegration {
    public static final String NAMESPACE = "displaydelight";
    private static final PlateHidingModernFixIntegration INSTANCE = new PlateHidingModernFixIntegration();

    private volatile BiFunction<? super ResourceLocation, Object, Object> wrapper;

    private PlateHidingModernFixIntegration() {
    }

    /** 事件时调用：记下 Display Delight 的包装函数并注册。 */
    public static void activate(BiFunction<? super ResourceLocation, Object, Object> wrapper) {
        INSTANCE.wrapper = wrapper;
        LazyModelWrapping.register(INSTANCE);
    }

    public static boolean handles(ResourceLocation id) {
        return id instanceof ModelResourceLocation;
    }

    @Override
    public BakedModel onBakedModelLoad(ResourceLocation location, UnbakedModel baseModel, BakedModel originalModel,
                                       ModelState state, ModelBakery bakery,
                                       Function<Material, TextureAtlasSprite> textureGetter) {
        BiFunction<? super ResourceLocation, Object, Object> fn = wrapper;
        if (fn == null || originalModel == null || !handles(location) || !NAMESPACE.equals(location.getNamespace())) {
            return originalModel;
        }
        return fn.apply(location, originalModel) instanceof BakedModel wrapped ? wrapped : originalModel;
    }
}
