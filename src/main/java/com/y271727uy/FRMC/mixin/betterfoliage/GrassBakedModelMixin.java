package com.y271727uy.FRMC.mixin.betterfoliage;

import com.eerussianguy.betterfoliage.model.GrassConnectionData;
import com.y271727uy.FRMC.integration.betterfoliage.GrassModelReadiness;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.eerussianguy.betterfoliage.model.GrassBakedModel", remap = false)
public abstract class GrassBakedModelMixin {
    @Shadow @Final private BakedModel[] models;
    @Shadow @Final private ResourceLocation modelLocation;
    @Shadow private TextureAtlasSprite dirtTex;
    @Shadow public abstract void init();

    // Dynamic baking can create this instance after Better Foliage's BakingCompleted pass.
    @Unique private final GrassModelReadiness frmc$grass = new GrassModelReadiness();

    @Unique
    private boolean frmc$ensureGrass(int meta) {
        if (!frmc$grass.isReady()) {
            frmc$grass.initialize(models, this::init, () -> dirtTex != null);
        }
        if (frmc$grass.usable(models, meta)) return true;
        if (frmc$grass.firstFailure()) {
            LoggerFactory.getLogger("FRMC-BetterFoliage").warn(
                    "Grass model {} unavailable at variant {}, using missing model", modelLocation, meta, frmc$grass.failure());
        }
        return false;
    }

    @Inject(method = "getQuads", at = @At("HEAD"), cancellable = true, require = 1)
    private void frmc$checkGrass(BlockState state, Direction face, RandomSource random, ModelData data,
                                 RenderType layer, CallbackInfoReturnable<List<BakedQuad>> cir) {
        GrassConnectionData connection = data.get(GrassConnectionData.PROPERTY);
        if (!frmc$ensureGrass(connection == null ? 0 : connection.get())) {
            cir.setReturnValue(Minecraft.getInstance().getModelManager().getMissingModel().getQuads(state, face, random));
        }
    }

    @Inject(method = {"m_6160_", "getParticleIcon"}, at = @At("HEAD"), cancellable = true, require = 1)
    private void frmc$checkGrassIcon(CallbackInfoReturnable<TextureAtlasSprite> cir) {
        if (!frmc$ensureGrass(0) || dirtTex == null) {
            cir.setReturnValue(Minecraft.getInstance().getModelManager().getMissingModel().getParticleIcon());
        }
    }
}
