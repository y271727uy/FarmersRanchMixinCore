package com.y271727uy.frmc.forgeturbo;

import com.y271727uy.frmc.forgeturbo.fmlloader.DiscoveryPatch;
import com.y271727uy.frmc.forgeturbo.fmlloader.JarJarCachePatch;
import com.y271727uy.frmc.forgeturbo.fmlloader.ModDirDiscovererPatch;
import com.y271727uy.frmc.forgeturbo.fmlloader.ModDirServicePrecheck;
import com.y271727uy.frmc.forgeturbo.fmlloader.ScannerPatch;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import com.y271727uy.frmc.forgeturbo.eventbus.EventWrapperPatch;
import com.y271727uy.frmc.forgeturbo.jdk.ModuleGraphPatch;
import com.y271727uy.frmc.forgeturbo.modlauncher.ClassPreload;
import com.y271727uy.frmc.forgeturbo.profile.StartupProfiler;
import com.y271727uy.frmc.forgeturbo.mixin.OpcodeNamePatch;
import com.y271727uy.frmc.forgeturbo.securejarhandler.JarPackagesPatch;

import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;

/**
 * ForgeTurbo 核心入口，由入口 jar（ForgeTurboBoot）在 premain 阶段调用。
 * <p>
 * {@link #start(Instrumentation, Map)} 的签名是与 Boot 的契约，不能改；内部实现可以随意变化。
 * 这里运行在 Boot 的内存类加载器里，Forge 还没启动：不能引用任何 Forge / Minecraft 类。
 */
public final class ForgeTurboCore {
    private static volatile Instrumentation instrumentation;
    private static volatile Consumer<String> logger = msg -> System.out.println("[ForgeTurbo] " + msg);
    private static volatile Path gameDir;

    private ForgeTurboCore() {
    }

    /** 契约入口：只用 JDK 类型。context 的键见 {@link BootContract}。 */
    public static void start(Instrumentation inst, Map<String, Object> context) {
        if (instrumentation != null) {
            log("core already started, ignoring");
            return;
        }
        Object log = context.get(BootContract.KEY_LOG);
        if (log instanceof Consumer<?>) {
            @SuppressWarnings("unchecked")
            Consumer<String> c = (Consumer<String>) log;
            logger = c;
        }
        int bootProtocol = context.get(BootContract.KEY_BOOT_PROTOCOL) instanceof Integer i ? i : 0;
        gameDir = context.get(BootContract.KEY_GAME_DIR) instanceof Path p ? p : null;
        openLogFile();
        // 协议 1 的 Boot 只有 premain
        premain = !BootContract.MODE_ATTACH.equals(context.get(BootContract.KEY_BOOT_MODE));
        instrumentation = inst;

        log("core " + version() + " started (" + (premain ? "premain" : "attach, early stages skipped")
                + ", boot " + context.get(BootContract.KEY_BOOT_VERSION)
                + ", protocol " + bootProtocol + ", game dir " + gameDir + ")");
        installFeatures(inst);
    }

    /**
     * 各项优化在这里注册。每项都有开关 {@code -Dforgeturbo.<name>=false}；
     * 只在 premain 下能做的（早于语言提供器的阶段）用 {@link #isPremain()} 判断。
     * 单项失败只记日志，不影响其他项和游戏启动。
     */
    private static void installFeatures(Instrumentation inst) {
        if (enabled("smoothBoot")) install("smoothBoot", () -> SmoothBootPatch.install(inst));
        if (Boolean.getBoolean("forgeturbo.startupProfile")) {
            if (enabled("fastConfigLoad")) log("fastConfigLoad: NightConfig opens before serialization; retaining writes, profiling only");
            install("startupProfile", () -> StartupProfiler.install(inst, gameDir()));
        }
        if (premain && enabled("modDirPrecheck")) {
            install("modDirPrecheck", () -> {
                Hooks.register(ModDirServicePrecheck.HOOK_KEY, new ModDirServicePrecheck());
                inst.addTransformer(new ModDirDiscovererPatch(), false);
            });
        }
        if (premain && enabled("parallelModDiscovery")) {
            install("parallelModDiscovery", () -> DiscoveryPatch.install(inst));
        }
        if (premain && enabled("jarJarCache")) {
            install("jarJarCache", () -> inst.addTransformer(new JarJarCachePatch(inst), false));
        }
        if (premain && enabled("scanCache")) {
            install("scanCache", () -> ScannerPatch.install(inst, gameDir()));
        }
        if (enabled("jarPackages")) {
            if (enabled("resourceIndex")) {
                install("resourceIndex", () -> com.y271727uy.frmc.forgeturbo.securejarhandler.ResourceIndexPatch.install(inst));
            }
            install("jarPackages", () -> {
                try {
                    JarPackagesPatch.install(inst, premain);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }
        if (enabled("classPreload")) {
            install("classPreload", () -> {
                try {
                    ClassPreload.install(inst, gameDir());
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }
        if (enabled("moduleGraph")) {
            install("moduleGraph", () -> {
                try {
                    ModuleGraphPatch.install(inst);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }
        if (enabled("mixinTargetIndex")) {
            install("mixinTargetIndex", () -> com.y271727uy.frmc.forgeturbo.mixin.MixinIndexPatch.install(inst));
        }

        if (enabled("mixinOpcodeName")) {
            install("mixinOpcodeName", () -> {
                try {
                    OpcodeNamePatch.install(inst, premain);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }
        if (enabled("eventWrappers")) {
            install("eventWrappers", () -> {
                try {
                    EventWrapperPatch.install(inst, premain);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }
    }

    private static boolean enabled(String feature) {
        return !"false".equalsIgnoreCase(System.getProperty("forgeturbo." + feature));
    }

    private static void install(String feature, Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            log("feature " + feature + " failed to install, skipped: " + t);
        }
    }

    private static volatile boolean premain;

    /**
     * true：由 -javaagent 启动，JVM 一开始就在，所有阶段都能优化。
     * false：没有启动参数、由 FRMC 动态挂载，Forge 已经跑到加载语言提供器，之前的阶段已经过去，
     * 已加载的类只能 retransform。
     */
    public static boolean isPremain() {
        return premain;
    }

    /** 由 Boot 启动后可用；未激活时为 null。 */
    public static Instrumentation instrumentation() {
        return instrumentation;
    }

    public static Path gameDir() {
        return gameDir;
    }

    public static void log(String message) {
        logger.accept(message);
        java.io.PrintWriter file = logFile;
        if (file != null) {
            synchronized (file) {
                file.println(java.time.LocalTime.now() + " " + message);
                file.flush();
            }
        }
    }

    private static volatile java.io.PrintWriter logFile;

    /**
     * 启动器不一定保留 javaagent 的标准输出，log4j 也要很晚才接管 System.out，
     * 所以核心另写一份 {@code <gameDir>/logs/forgeturbo-agent.log}（每次启动覆盖）。
     */
    private static void openLogFile() {
        if (gameDir == null) {
            return;
        }
        try {
            Path dir = java.nio.file.Files.createDirectories(gameDir.resolve("logs"));
            logFile = new java.io.PrintWriter(java.nio.file.Files.newBufferedWriter(dir.resolve("forgeturbo-agent.log"),
                    java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            logger.accept("cannot open logs/forgeturbo-agent.log: " + e);
        }
    }

    static String version() {
        String v = ForgeTurboCore.class.getPackage().getImplementationVersion();
        return v != null ? v : "dev";
    }
}
