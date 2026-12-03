package com.y271727uy.FRMC.mixin.citadel.model;

import com.github.alexthe666.citadel.animation.IAnimatedEntity;
import com.github.alexthe666.citadel.client.model.ModelAnimator;
import com.y271727uy.FRMC.integration.citadel.CitadelClientRelease;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 登记每个 animator，退出世界时由 {@link CitadelClientRelease} 清空它记着的实体。 */
@Mixin(value = ModelAnimator.class, remap = false)
public abstract class ModelAnimatorReleaseMixin implements CitadelClientRelease.Releasable {
    @Shadow private IAnimatedEntity entity;

    @Inject(method = "<init>", at = @At("TAIL"), remap = false, require = 1)
    private void frmc$track(CallbackInfo ci) {
        CitadelClientRelease.track(this);
    }

    @Override
    public void frmc$releaseEntity() {
        entity = null;
    }
}
