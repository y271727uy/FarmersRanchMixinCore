package com.y271727uy.FRMC.integration.geckolib;

import com.mojang.logging.LogUtils;
import com.y271727uy.FRMC.FRMCMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * GeckoLib 每渲染一个模型，{@code GeoModel.applyMolangQueries} / {@code handleAnimations} 都往全局静态表
 * {@code MolangParser.VARIABLES} 里写一批 {@code query.*} 取值 lambda，捕获当前的 ClientLevel、实体或
 * {@code AnimationState}。退回标题后没有渲染再覆盖它们，最后一帧的 lambda 就一直拉着上一个世界。
 *
 * <p>登出时把所有 {@code query.*} 变量设回常量 0：这正是 {@code MolangParser.registerAdditionalVariables}
 * 注册它们时的初始值，而且它们每次渲染前都会被重新写入，下一帧就恢复真实值。{@code math.pi} 之类的常量
 * 不是 {@code query.} 开头，不会被碰到。
 */
@Mod.EventBusSubscriber(value = Dist.CLIENT, modid = FRMCMod.MODID)
public final class GeckoLibClientRelease {
    private static final Logger LOGGER = LogUtils.getLogger();

    private GeckoLibClientRelease() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        if (!ModList.get().isLoaded("geckolib")) {
            return;
        }
        try {
            GeckoLibAccess.resetQueryVariables();
        } catch (RuntimeException | LinkageError e) {
            LOGGER.debug("[FRMC] Could not reset GeckoLib molang query variables", e);
        }
    }

    /** 单独成类，未安装 GeckoLib 时不会链接它的类。 */
    private static final class GeckoLibAccess {
        private static void resetQueryVariables() {
            // 资源重载时工作线程可能在解析表达式时注册新变量；先拷一份再改，避免边遍历边被修改。
            List<software.bernie.geckolib.core.molang.LazyVariable> variables =
                    new ArrayList<>(software.bernie.geckolib.core.molang.MolangParser.VARIABLES.values());
            for (software.bernie.geckolib.core.molang.LazyVariable variable : variables) {
                if (variable.getName().startsWith("query.")) {
                    variable.set(0.0D);
                }
            }
        }
    }
}
