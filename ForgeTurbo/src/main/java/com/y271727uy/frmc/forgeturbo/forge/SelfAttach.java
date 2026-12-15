package com.y271727uy.frmc.forgeturbo.forge;

import com.y271727uy.frmc.forgeturbo.BootContract;
import org.apache.logging.log4j.Logger;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 没有 -javaagent 启动参数时，把入口 jar 动态挂到本进程上。
 * <p>
 * 本进程不能直接挂自己（需要 -Djdk.attach.allowAttachSelf=true），这里用同一个 java 可执行文件
 * 起一个短命子进程（入口 jar 里的 SelfAttacher）来挂。不用 Unsafe、不用原生库；
 * JDK 21+ 会打印一条“动态加载了 agent”的警告，属正常现象。
 * <p>
 * loadAgent 会等目标进程里的 agentmain 跑完才返回，所以子进程正常退出时，核心已经启动。
 * 任何失败只记日志，游戏照常启动（只是没有 ForgeTurbo）。
 */
final class SelfAttach {
    private static final long TIMEOUT_SECONDS = 30;

    private SelfAttach() {
    }

    /** @return 核心是否已经激活 */
    static boolean attach(Path bootJar, Path gameDir, Logger logger) {
        if (System.getProperty(BootContract.PROP_BOOT_ACTIVE) != null) {
            return true;
        }
        if (Boolean.getBoolean(BootContract.PROP_DISABLE)) {
            return false;
        }
        // 互斥：手动挂了 -javaagent（哪怕它没启动成功）就绝不自挂，避免同一进程出现两份核心
        if (ManualAgentDetector.find().isPresent()) {
            return false;
        }
        if ("false".equalsIgnoreCase(System.getProperty(BootContract.PROP_ATTACH))) {
            logger.info("Self-attach disabled by -D{}=false", BootContract.PROP_ATTACH);
            return false;
        }
        if (ModuleLayer.boot().findModule("jdk.attach").isEmpty()) {
            logger.info("This Java runtime has no jdk.attach module, ForgeTurbo stays off without -javaagent");
            return false;
        }

        String java = javaExecutable();
        List<String> command = List.of(
                java, "-cp", bootJar.toString(), BootContract.SELF_ATTACHER_CLASS,
                Long.toString(ProcessHandle.current().pid()), bootJar.toString(), "gameDir=" + gameDir);
        long start = System.nanoTime();
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            StringBuilder output = new StringBuilder();
            Thread reader = new Thread(() -> {
                try (BufferedReader in = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), Charset.defaultCharset()))) {
                    String line;
                    while ((line = in.readLine()) != null) {
                        output.append(line).append('\n');
                    }
                } catch (Exception ignored) {
                    // 子进程被杀时流会断开
                }
            }, "ForgeTurbo-SelfAttach-Output");
            reader.setDaemon(true);
            reader.start();

            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                logger.warn("Self-attach timed out after {}s, ForgeTurbo stays off", TIMEOUT_SECONDS);
                return false;
            }
            reader.join(1000);
            int exit = process.exitValue();
            boolean active = System.getProperty(BootContract.PROP_BOOT_ACTIVE) != null;
            long ms = (System.nanoTime() - start) / 1_000_000;
            if (exit == 0 && active) {
                logger.info("ForgeTurbo attached in {} ms (add -javaagent:{} to also speed up the earliest stages)",
                        ms, BootContract.BOOT_JAR_FILE_NAME);
            } else {
                logger.warn("Self-attach failed (exit {}, {} ms): {}", exit, ms, output.toString().trim());
            }
            return active;
        } catch (Exception e) {
            logger.warn("Self-attach failed", e);
            return false;
        }
    }

    /** 优先用本进程的可执行文件（java 或 javaw），拿不到时退回 java.home。 */
    private static String javaExecutable() {
        var command = ProcessHandle.current().info().command();
        if (command.isPresent() && Files.isRegularFile(Path.of(command.get()))) {
            return command.get();
        }
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        return Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java").toString();
    }
}
