package com.y271727uy.FRMC.integration.citadel;

import com.y271727uy.FRMC.FRMCMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Citadel 的 {@code ModelAnimator.entity} 记着上一个被动画的实体，用完从不清空。下游 mod 普遍把模型做成静态单例
 * （例如 Untamed Wilds 的 {@code RendererCamel.CAMEL_MODEL}），于是退回标题后，最后渲染的那只生物和它的
 * ClientLevel 一直被拖着，直到下次进世界渲染同种生物才被覆盖。
 *
 * <p>{@code ModelAnimatorReleaseMixin} 在每个 animator 创建时把它登记到这里（弱引用，不影响模型被回收），
 * 退出世界时统一清空 {@code entity}。Citadel 模型每次渲染都先 {@code animator.update(entity)} 再做动画，
 * 而退回标题后不再渲染实体，所以清空不影响任何渲染。只在登出时清，不在切换维度时清。
 */
@Mod.EventBusSubscriber(value = Dist.CLIENT, modid = FRMCMod.MODID)
public final class CitadelClientRelease {
    private static final Set<Releasable> ANIMATORS = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));

    private CitadelClientRelease() {
    }

    /** 由 mixin 混入 {@code ModelAnimator} 实现。 */
    public interface Releasable {
        void frmc$releaseEntity();
    }

    public static void track(Releasable animator) {
        ANIMATORS.add(animator);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        if (ANIMATORS.isEmpty()) {
            return;
        }
        List<Releasable> snapshot;
        synchronized (ANIMATORS) {
            snapshot = new ArrayList<>(ANIMATORS);
        }
        for (Releasable animator : snapshot) {
            animator.frmc$releaseEntity();
        }
    }
}
