package com.y271727uy.FRMC.integration.oculus.flywheel;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.y271727uy.FRMC.integration.oculus.flywheel.backend.IrisFlwBackends;
import net.irisshaders.iris.api.v0.IrisApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class IrisFlwCompat {
    public static final String NAMESPACE = "irisflw";
    public static final Logger LOGGER = LoggerFactory.getLogger("FRMC/IrisFlw");

    private IrisFlwCompat() {
    }

    public static void init() {
        IrisFlwBackends.init();
    }

    public static boolean isEnabled() {
        return EmbeddiumPortConfig.oculusFlywheelCompat();
    }

    public static boolean isShaderPackInUse() {
        return isEnabled() && IrisApi.getInstance().isShaderPackInUse();
    }

    public static boolean isUsingExtendedVertexFormat() {
        return isShaderPackInUse();
    }
}
