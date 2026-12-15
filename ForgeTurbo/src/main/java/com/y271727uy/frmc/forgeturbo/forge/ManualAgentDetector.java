package com.y271727uy.frmc.forgeturbo.forge;

import com.y271727uy.frmc.forgeturbo.BootContract;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.jar.JarFile;

/**
 * 判断玩家是否手动挂了 ForgeTurbo 的 -javaagent（不论它是否启动成功）。手动挂了就绝不自挂。
 * <ol>
 *   <li>协议 2 起的入口 jar 在 premain 一开始设置 {@link BootContract#PROP_BOOT_PREMAIN}；</li>
 *   <li>兜底（旧入口 jar、改过文件名）：扫描 JVM 启动参数里的每个 -javaagent，
 *       其 jar 的 Premain-Class 是我们的入口类即算；jar 读不了时按文件名判断。</li>
 * </ol>
 */
final class ManualAgentDetector {
    private static final String JAVAAGENT = "-javaagent:";

    private ManualAgentDetector() {
    }

    /** @return 手动挂的入口 jar 路径（找不到具体路径时为空串）；没有手动挂时为 empty */
    static Optional<String> find() {
        if (System.getProperty(BootContract.PROP_BOOT_PREMAIN) != null) {
            return Optional.of("");
        }
        try {
            for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
                if (!arg.startsWith(JAVAAGENT)) {
                    continue;
                }
                String spec = arg.substring(JAVAAGENT.length());
                int eq = spec.indexOf('=');
                String jar = (eq >= 0 ? spec.substring(0, eq) : spec).trim();
                if (jar.length() >= 2 && jar.startsWith("\"") && jar.endsWith("\"")) {
                    jar = jar.substring(1, jar.length() - 1);
                }
                if (isOurBootJar(jar)) {
                    return Optional.of(jar);
                }
            }
        } catch (Throwable ignored) {
            // 没有 java.management 之类：只依赖系统属性
        }
        return Optional.empty();
    }

    private static boolean isOurBootJar(String jar) {
        try {
            Path path = Path.of(jar);
            if (Files.isRegularFile(path)) {
                try (JarFile file = new JarFile(path.toFile())) {
                    var manifest = file.getManifest();
                    if (manifest != null) {
                        return BootContract.BOOT_AGENT_CLASS.equals(
                                manifest.getMainAttributes().getValue("Premain-Class"));
                    }
                }
            }
        } catch (Exception ignored) {
            // 读不了就按文件名判断
        }
        String name = jar.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        return name.startsWith("forgeturboboot");
    }
}
