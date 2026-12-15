package com.y271727uy.frmc.forgeturbo.boot;

import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * ForgeTurbo 的 -javaagent 入口（{@code -javaagent:ForgeTurboBoot.jar}）。
 * <p>
 * 它只做一件事：在 mods 目录里找到带着 ForgeTurbo 核心的 FRMC jar，把嵌套的核心 jar 读进内存加载，
 * 按 {@link BootContract} 调用核心入口。核心随 FRMC 更新，这个 jar 本身几乎不变。
 * <p>
 * 任何失败都只打印日志、绝不抛出：-javaagent 出错会让整个 JVM 起不来。
 * <p>
 * agent 参数（可选，逗号分隔）：{@code gameDir=<路径>,mods=<路径>}。
 * 默认 gameDir 为本 jar 所在目录（它就是被解压到实例根目录的），mods 为 gameDir/mods。
 */
public final class ForgeTurboBoot {
    private static final String LOG_PREFIX = "[ForgeTurbo/Boot] ";
    private static final String JARJAR_DIR = "META-INF/jarjar/";

    private ForgeTurboBoot() {
    }

    /** {@code -javaagent:ForgeTurboBoot.jar} 启动时调用。 */
    public static void premain(String args, Instrumentation inst) {
        // 先于一切：标记“手动挂了参数”，即使后面失败也不允许再自挂
        System.setProperty(BootContract.PROP_BOOT_PREMAIN, "true");
        run(args, inst, BootContract.MODE_PREMAIN);
    }

    /** 没有启动参数时，由 FRMC 里的 ForgeTurbo 通过 {@link SelfAttacher} 动态挂载调用。 */
    public static void agentmain(String args, Instrumentation inst) {
        if (System.getProperty(BootContract.PROP_BOOT_PREMAIN) != null) {
            log("-javaagent is already set, ignoring self-attach");
            return;
        }
        run(args, inst, BootContract.MODE_ATTACH);
    }

    private static void run(String args, Instrumentation inst, String mode) {
        try {
            boot(args == null ? "" : args, inst, mode);
        } catch (Throwable t) {
            log("failed, game continues without ForgeTurbo: " + t);
            t.printStackTrace();
        }
    }

    private static void boot(String args, Instrumentation inst, String mode) throws Exception {
        if (Boolean.getBoolean(BootContract.PROP_DISABLE)) {
            log("disabled by -D" + BootContract.PROP_DISABLE + "=true");
            return;
        }
        if (System.getProperty(BootContract.PROP_BOOT_ACTIVE) != null) {
            log("already active, ignoring duplicate -javaagent");
            return;
        }

        Map<String, String> options = parseArgs(args);
        Path bootJar = ownJar();
        Path gameDir = options.containsKey("gameDir")
                ? Path.of(options.get("gameDir")).toAbsolutePath().normalize()
                : (bootJar != null ? bootJar.getParent() : Path.of("").toAbsolutePath());
        Path modsDir = options.containsKey("mods")
                ? Path.of(options.get("mods")).toAbsolutePath().normalize()
                : gameDir.resolve("mods");

        CoreJar core = findCore(modsDir);
        if (core == null) {
            log("no FRMC jar with ForgeTurbo core found in " + modsDir + ", nothing to do");
            return;
        }

        Attributes attrs = core.manifest().getMainAttributes();
        String entry = attrs.getValue(BootContract.ATTR_CORE_ENTRY);
        int minProtocol = parseInt(attrs.getValue(BootContract.ATTR_MIN_BOOT_PROTOCOL), 1);
        if (minProtocol > BootContract.PROTOCOL) {
            log("core in " + core.source().getFileName() + " needs boot protocol " + minProtocol
                    + " but this boot is " + BootContract.PROTOCOL
                    + "; ForgeTurbo stays off. Launch once WITHOUT the -javaagent argument so FRMC can update "
                    + (bootJar != null ? bootJar.getFileName() : "ForgeTurboBoot.jar")
                    + " (do not just delete it while the argument is set: the JVM will not start)");
            return;
        }

        InMemoryJarClassLoader loader = new InMemoryJarClassLoader(
                core.entries(), core.manifest(), core.source(), ForgeTurboBoot.class.getClassLoader());
        Method start = loader.loadClass(entry).getMethod(BootContract.ENTRY_METHOD, Instrumentation.class, Map.class);
        if (!Modifier.isStatic(start.getModifiers())) {
            log("core entry " + entry + "." + BootContract.ENTRY_METHOD + " is not static, skipping");
            return;
        }

        Map<String, Object> context = new HashMap<>();
        context.put(BootContract.KEY_BOOT_PROTOCOL, BootContract.PROTOCOL);
        context.put(BootContract.KEY_BOOT_VERSION, bootVersion());
        if (bootJar != null) {
            context.put(BootContract.KEY_BOOT_JAR, bootJar);
        }
        context.put(BootContract.KEY_GAME_DIR, gameDir);
        context.put(BootContract.KEY_MODS_DIR, modsDir);
        context.put(BootContract.KEY_CORE_SOURCE, core.source());
        context.put(BootContract.KEY_AGENT_ARGS, args);
        context.put(BootContract.KEY_LOG, (Consumer<String>) msg -> System.out.println("[ForgeTurbo] " + msg));
        context.put(BootContract.KEY_BOOT_MODE, mode);

        log("boot " + bootVersion() + " (" + mode + ") starting core from " + core.source().getFileName());
        try {
            start.invoke(null, inst, Collections.unmodifiableMap(context));
        } catch (InvocationTargetException e) {
            throw e.getCause() instanceof Exception ex ? ex : e;
        }
        System.setProperty(BootContract.PROP_BOOT_ACTIVE, bootVersion());
    }

    /** 嵌套在 FRMC 里的核心 jar，已整个读进内存。 */
    private record CoreJar(Path source, Manifest manifest, Map<String, byte[]> entries) {
    }

    /**
     * 先看文件名以 frmc 开头的 jar，再看其余的；只检查 META-INF/jarjar/ 下名字含 forgeturbo 的嵌套 jar，
     * 以 manifest 里有 {@link BootContract#ATTR_CORE_ENTRY} 为准。
     */
    private static CoreJar findCore(Path modsDir) throws IOException {
        if (!Files.isDirectory(modsDir)) {
            return null;
        }
        List<Path> jars = new ArrayList<>();
        try (Stream<Path> list = Files.list(modsDir)) {
            list.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .filter(Files::isRegularFile)
                    .forEach(jars::add);
        }
        jars.sort((a, b) -> Boolean.compare(!isFrmcName(a), !isFrmcName(b)));

        for (Path jar : jars) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                var it = zip.entries();
                while (it.hasMoreElements()) {
                    ZipEntry e = it.nextElement();
                    String name = e.getName();
                    if (e.isDirectory() || !name.startsWith(JARJAR_DIR) || !name.endsWith(".jar")
                            || !name.toLowerCase(Locale.ROOT).contains("forgeturbo")) {
                        continue;
                    }
                    byte[] nested;
                    try (var in = zip.getInputStream(e)) {
                        nested = in.readAllBytes();
                    }
                    InMemoryJar parsed = InMemoryJar.read(nested);
                    if (parsed.manifest() != null
                            && parsed.manifest().getMainAttributes().getValue(BootContract.ATTR_CORE_ENTRY) != null) {
                        return new CoreJar(jar, parsed.manifest(), parsed.entries());
                    }
                }
            } catch (IOException ex) {
                // 不是合法 zip 的文件：跳过，交给 Forge 自己报错
            }
        }
        return null;
    }

    private static boolean isFrmcName(Path p) {
        return p.getFileName().toString().toLowerCase(Locale.ROOT).startsWith("frmc");
    }

    private static Map<String, String> parseArgs(String args) {
        Map<String, String> out = new HashMap<>();
        for (String part : args.split(",")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                out.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
            }
        }
        return out;
    }

    private static Path ownJar() {
        try {
            var src = ForgeTurboBoot.class.getProtectionDomain().getCodeSource();
            if (src == null || src.getLocation() == null) {
                return null;
            }
            Path p = Path.of(src.getLocation().toURI()).toAbsolutePath().normalize();
            return Files.isRegularFile(p) ? p : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String bootVersion() {
        String v = ForgeTurboBoot.class.getPackage().getImplementationVersion();
        return v != null ? v : "dev";
    }

    private static int parseInt(String s, int fallback) {
        if (s == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    static void log(String message) {
        System.out.println(LOG_PREFIX + message);
    }
}
