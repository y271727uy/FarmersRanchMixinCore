package com.y271727uy.frmc.forgeturbo.forge;

import com.y271727uy.frmc.forgeturbo.BootContract;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.forgespi.language.ILifecycleEvent;
import net.minecraftforge.forgespi.language.IModLanguageProvider;
import net.minecraftforge.forgespi.language.ModFileScanData;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 不提供任何语言，只借用 IModLanguageProvider 这个 Forge 会在早期构造的服务点
 * （PLUGIN 层已建好、mod class 扫描尚未提交、游戏类加载器尚未建立）。ForgeTurbo 作为 jarJar 的 LIBRARY
 * 进入 PLUGIN 层后，在这里：
 * <ol>
 *   <li>把入口 jar 解压到实例根目录，供 {@code -javaagent:ForgeTurboBoot.jar} 使用；
 *       只在文件缺失或内容不同时写入，正被 agent 占用时（Windows 下无法替换）跳过并提示；</li>
 *   <li>如果没有 -javaagent，把入口 jar 动态挂到本进程（{@link SelfAttach}），
 *       更早的阶段改不了，其余优化照常。</li>
 * </ol>
 * 任何异常都只记日志，不影响游戏启动。
 */
public final class BootJarExtractor implements IModLanguageProvider {
    private static final Logger LOGGER = LogManager.getLogger("ForgeTurbo");

    /** LanguageLoadingProvider 会把 ServiceLoader 遍历两次（count() 一次、forEach 一次），本类会被构造两次。 */
    private static final AtomicBoolean RAN = new AtomicBoolean();

    public BootJarExtractor() {
        if (!RAN.compareAndSet(false, true)) {
            return;
        }
        System.getProperties().remove(Hooks.PREFIX + "fml.jarJarCache");
        logReports();
        if (Boolean.getBoolean(BootContract.PROP_DISABLE)) {
            LOGGER.info("ForgeTurbo disabled by -D{}=true", BootContract.PROP_DISABLE);
            return;
        }
        try {
            Path gameDir = FMLPaths.GAMEDIR.get();
            Path bootJar = extract(gameDir);
            if (System.getProperty(BootContract.PROP_BOOT_ACTIVE) != null) {
                return; // -javaagent 已经启动了核心
            }
            var manual = ManualAgentDetector.find();
            if (manual.isPresent()) {
                // 互斥：手动挂了参数但没启动成功（原因见日志里的 [ForgeTurbo/Boot]），不再自挂
                LOGGER.warn("ForgeTurbo -javaagent{} is set but the core did not start; "
                                + "not self-attaching, see the [ForgeTurbo/Boot] lines above",
                        manual.get().isEmpty() ? "" : " (" + manual.get() + ")");
                return;
            }
            if (bootJar != null && !SelfAttach.attach(bootJar, gameDir, LOGGER)) {
                hint(bootJar);
            }
        } catch (Throwable t) {
            LOGGER.warn("ForgeTurbo bootstrap failed, game continues without it", t);
        }
    }

    /** @return 可用的入口 jar（与内置的一致）；不可用时返回 null */
    private Path extract(Path gameDir) throws IOException {
        byte[] embedded;
        try (InputStream in = BootJarExtractor.class.getResourceAsStream("/" + BootContract.EMBEDDED_BOOT_JAR)) {
            if (in == null) {
                LOGGER.warn("{} is missing from the ForgeTurbo jar", BootContract.EMBEDDED_BOOT_JAR);
                return null;
            }
            embedded = in.readAllBytes();
        }

        Path target = gameDir.resolve(BootContract.BOOT_JAR_FILE_NAME);
        if (Files.isRegularFile(target) && Arrays.equals(Files.readAllBytes(target), embedded)) {
            return target;
        }

        Path tmp = Files.createTempFile(gameDir, "ForgeTurboBoot", ".jar.tmp");
        try {
            Files.write(tmp, embedded);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            LOGGER.info("Extracted {} to {}", BootContract.BOOT_JAR_FILE_NAME, target);
            return target;
        } catch (IOException e) {
            // 最常见：入口 jar 正作为 -javaagent 被本进程占用，Windows 不允许替换（此时核心已经在跑）
            LOGGER.info("{} differs from the bundled one but could not be replaced ({}); "
                    + "launch once without the -javaagent argument to update it", target, e.toString());
            return null;
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /**
     * premain 阶段 log4j 还没起来，核心把各项统计放在 forgeturbo.report.* 系统属性里，
     * 这里转写进 Forge 的日志文件后删除。
     */
    private static void logReports() {
        try {
            for (String key : System.getProperties().stringPropertyNames()) {
                if (key.startsWith(Hooks.REPORT_PREFIX)) {
                    LOGGER.info("{}", System.getProperty(key));
                    System.clearProperty(key);
                }
            }
        } catch (Throwable ignored) {
            // 统计而已
        }
    }

    private static void hint(Path bootJar) {
        LOGGER.info("ForgeTurbo is not active. Add -javaagent:\"{}\" to the JVM arguments to enable it", bootJar);
    }

    @Override
    public String name() {
        return "forgeturbo_boot";
    }

    @Override
    public Consumer<ModFileScanData> getFileVisitor() {
        return scanData -> {
        };
    }

    @Override
    public <R extends ILifecycleEvent<R>> void consumeLifecycleEvent(Supplier<R> consumeEvent) {
    }
}
