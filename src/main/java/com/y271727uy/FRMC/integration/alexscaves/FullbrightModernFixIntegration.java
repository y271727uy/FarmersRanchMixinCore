package com.y271727uy.FRMC.integration.alexscaves;

import com.github.alexmodguy.alexscaves.client.model.baked.BakedModelShadeLayerFullbright;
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

import java.util.List;
import java.util.function.Function;

/**
 * Alex's Caves 开着 emissiveBlockModels 时，把模型表里位置以 FULLBRIGHTS 某前缀开头的模型包成
 * BakedModelShadeLayerFullbright。这里在 ModernFix 烘焙顶层模型（{@link ModelResourceLocation}）时按同样的条件包装。
 * 配置与前缀表在事件时取，与原逻辑读取的时机相同。非顶层位置（子模型）不碰，避免重复包装。
 */
public final class FullbrightModernFixIntegration implements ModernFixClientIntegration {
    private static final FullbrightModernFixIntegration INSTANCE = new FullbrightModernFixIntegration();

    /** null：当前资源重载里不包装（配置关闭或尚未启用）。 */
    private volatile List<String> prefixes;

    private FullbrightModernFixIntegration() {
    }

    /** 事件时调用：记下本次重载的配置与前缀表并注册。 */
    public static void activate(boolean enabled, List<String> fullbrightPrefixes) {
        INSTANCE.prefixes = enabled ? List.copyOf(fullbrightPrefixes) : null;
        LazyModelWrapping.register(INSTANCE);
    }

    public static boolean handles(ResourceLocation id) {
        return id instanceof ModelResourceLocation;
    }

    /** 与原条件 {@code key.toString().startsWith(prefix)} 相同；':' 只出现在命名空间之后，命名空间不符的直接排除。 */
    public static boolean matches(ResourceLocation key, String prefix) {
        int colon = prefix.indexOf(':');
        if (colon >= 0) {
            String namespace = key.getNamespace();
            if (namespace.length() != colon || !prefix.startsWith(namespace)) {
                return false;
            }
        }
        return key.toString().startsWith(prefix);
    }

    @Override
    public BakedModel onBakedModelLoad(ResourceLocation location, UnbakedModel baseModel, BakedModel originalModel,
                                       ModelState state, ModelBakery bakery,
                                       Function<Material, TextureAtlasSprite> textureGetter) {
        List<String> list = prefixes;
        if (list == null || originalModel == null || !handles(location)) {
            return originalModel;
        }
        for (String prefix : list) {
            if (matches(location, prefix)) {
                return new BakedModelShadeLayerFullbright(originalModel);
            }
        }
        return originalModel;
    }
}
