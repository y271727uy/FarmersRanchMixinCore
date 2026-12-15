package com.y271727uy.FRMC.mixin.almostunified;

import com.almostreliable.unified.config.DuplicationConfig;
import com.almostreliable.unified.recipe.RecipeLink;
import com.almostreliable.unified.recipe.RecipeTransformer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.y271727uy.FRMC.integration.almostunified.RecipeDuplicateIndex;
import java.util.Collection;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = RecipeTransformer.class, remap = false)
public abstract class RecipeTransformerMixin {
    @Shadow @Final private DuplicationConfig duplicationConfig;

    @WrapOperation(method = "handleDuplicates", at = @At(value = "INVOKE", target =
            "Lcom/almostreliable/unified/recipe/RecipeTransformer;handleDuplicate(Lcom/almostreliable/unified/recipe/RecipeLink;Ljava/util/List;)Z"))
    private boolean frmc$filterCandidates(RecipeTransformer instance, RecipeLink current, List<RecipeLink> recipes,
            Operation<Boolean> original, @Local(argsOnly = true) Collection<RecipeLink> queries,
            @Share("frmc$duplicateIndex") LocalRef<RecipeDuplicateIndex> shared) {
        if (recipes.size() >= 128 && queries.size() >= 16 && !duplicationConfig.shouldIgnoreRecipe(current)) {
            if (shared.get() == null) {
                shared.set(new RecipeDuplicateIndex(recipes, duplicationConfig));
            }
            recipes = shared.get().candidates(current);
        }
        return original.call(instance, current, recipes);
    }
}
