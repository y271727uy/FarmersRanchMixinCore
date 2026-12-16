package com.y271727uy.frmc.forgeturbo.jdk;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.ModuleVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.instrument.Instrumentation;
import java.lang.module.Configuration;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReference;
import java.lang.module.ResolvedModule;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 在子 JVM 里分别不带 / 带补丁解析同一组模块（父子两层配置，大量自动模块，加几个 requires transitive 的显式模块），
 * 逐个模块比较 reads，必须完全相同。额外的 JDK 可用环境变量 FORGETURBO_TEST_JDKS（分号分隔的 java.home）加进来。
 */
class ModuleGraphPatchTest {
    private static final String REPORT = "forgeturbo.report.moduleGraph";

    @TempDir
    Path tmp;

    @Test
    void patchesRunningJdkResolverOrRecognisesUpstreamFix() throws Exception {
        byte[] original;
        try (InputStream in = Object.class.getModule().getResourceAsStream("java/lang/module/Resolver.class")) {
            assertNotNull(in);
            original = in.readAllBytes();
        }
        byte[] patched = ModuleGraphPatch.patch(original, ModuleGraphHook.HOOK_KEY);
        if (Runtime.version().feature() <= 21) {
            assertNotNull(patched, "JDK " + Runtime.version() + " Resolver should be patched");
            String text = new String(patched, StandardCharsets.ISO_8859_1);
            assertTrue(text.contains(ModuleGraphHook.HOOK_KEY));
        }
    }

    @Test
    void sameReadabilityGraphWithAndWithoutPatch() throws Exception {
        Path parent = Files.createDirectories(tmp.resolve("parent"));
        Path child = Files.createDirectories(tmp.resolve("child"));
        for (int i = 0; i < 40; i++) {
            automatic(parent.resolve("pauto" + i + ".jar"), "pauto" + i);
        }
        explicit(parent.resolve("pex.a.jar"), "pex.a", Map.of("pauto1", true));
        explicit(parent.resolve("pex.b.jar"), "pex.b", Map.of("pex.a", true));
        for (int i = 0; i < 80; i++) {
            automatic(child.resolve("cauto" + i + ".jar"), "cauto" + i);
        }
        explicit(child.resolve("cex.a.jar"), "cex.a", Map.of("cauto0", true, "pex.b", false));
        explicit(child.resolve("cex.b.jar"), "cex.b", Map.of("cex.a", false, "cauto5", true));
        explicit(child.resolve("cex.c.jar"), "cex.c", Map.of("cex.b", true, "pauto3", false));
        explicit(child.resolve("cex.d.jar"), "cex.d", Map.of("cex.c", false));

        Path agent = agentJar();
        List<String> javas = new ArrayList<>();
        javas.add(System.getProperty("java.home"));
        String extra = System.getenv("FORGETURBO_TEST_JDKS");
        if (extra != null) {
            for (String home : extra.split(";")) {
                if (!home.isBlank() && Files.isDirectory(Path.of(home.trim()))) {
                    javas.add(home.trim());
                }
            }
        }
        for (String home : javas) {
            String plain = run(home, null, parent, child);
            String patched = run(home, agent, parent, child);
            assertTrue(plain.contains("cex.d ->"), plain);
            String[] p = splitReport(patched);
            assertEquals(plain, p[0], "graph differs on " + home);
            int feature = feature(home);
            if (feature <= 21) {
                assertTrue(p[1].matches("(?s).*skipped propagation for [1-9].*"), home + ": " + p[1]);
            }
        }
    }

    private static int feature(String home) throws IOException {
        Path release = Path.of(home, "release");
        if (Files.exists(release)) {
            for (String line : Files.readAllLines(release)) {
                if (line.startsWith("JAVA_VERSION=")) {
                    String v = line.substring(line.indexOf('"') + 1);
                    return Integer.parseInt(v.split("[.\"]")[0]);
                }
            }
        }
        return Runtime.version().feature();
    }

    private static String[] splitReport(String out) {
        int i = out.indexOf("REPORT=");
        return i < 0 ? new String[]{out, ""} : new String[]{out.substring(0, i).stripTrailing(), out.substring(i)};
    }

    private String run(String javaHome, Path agent, Path parent, Path child) throws Exception {
        List<String> cmd = new ArrayList<>();
        cmd.add(Path.of(javaHome, "bin", "java").toString());
        if (agent != null) {
            cmd.add("-javaagent:" + agent);
        }
        cmd.add("-cp");
        cmd.add(System.getProperty("java.class.path"));
        cmd.add(Probe.class.getName());
        cmd.add(parent.toString());
        cmd.add(child.toString());
        Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(process.waitFor(2, TimeUnit.MINUTES));
        assertEquals(0, process.exitValue(), out);
        // 只保留图和报告行，去掉核心的日志
        return out.lines().filter(l -> l.contains(" -> ") || l.startsWith("REPORT="))
                .collect(Collectors.joining("\n"));
    }

    private Path agentJar() throws IOException {
        Path jar = tmp.resolve("agent.jar");
        Manifest mf = new Manifest();
        mf.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        mf.getMainAttributes().putValue("Premain-Class", TestAgent.class.getName());
        mf.getMainAttributes().putValue("Can-Retransform-Classes", "true");
        try (OutputStream out = Files.newOutputStream(jar); JarOutputStream jos = new JarOutputStream(out, mf)) {
            jos.flush();
        }
        return jar;
    }

    private static void automatic(Path jar, String name) throws IOException {
        try (JarOutputStream jos = new JarOutputStream(Files.newOutputStream(jar))) {
            jos.putNextEntry(new JarEntry(name + "/Dummy.class"));
            jos.write(new byte[]{(byte) 0xCA, (byte) 0xFE});
            jos.closeEntry();
        }
    }

    private static void explicit(Path jar, String name, Map<String, Boolean> requires) throws IOException {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V9, Opcodes.ACC_MODULE, "module-info", null, null, null);
        ModuleVisitor mv = cw.visitModule(name, 0, null);
        mv.visitRequire("java.base", Opcodes.ACC_MANDATED, null);
        requires.forEach((dep, transitive) -> mv.visitRequire(dep, transitive ? Opcodes.ACC_TRANSITIVE : 0, null));
        mv.visitEnd();
        cw.visitEnd();
        try (JarOutputStream jos = new JarOutputStream(Files.newOutputStream(jar))) {
            jos.putNextEntry(new JarEntry("module-info.class"));
            jos.write(cw.toByteArray());
            jos.closeEntry();
        }
    }

    public static final class TestAgent {
        public static void premain(String args, Instrumentation inst) throws Exception {
            ModuleGraphPatch.install(inst);
        }
    }

    /** 子 JVM：像 modlauncher 那样以目录里全部模块为根解析两层，按名字排序打印每个模块读的模块（名字@所在层）。 */
    public static final class Probe {
        public static void main(String[] args) {
            Configuration boot = ModuleLayer.boot().configuration();
            Configuration parent = resolve(Path.of(args[0]), boot);
            Configuration child = resolve(Path.of(args[1]), parent);
            Map<Configuration, String> names = new IdentityHashMap<>();
            names.put(boot, "boot");
            names.put(parent, "parent");
            names.put(child, "child");
            for (Configuration cf : List.of(parent, child)) {
                cf.modules().stream().sorted(Comparator.comparing(ResolvedModule::name)).forEach(m -> {
                    String reads = m.reads().stream()
                            .map(r -> r.name() + "@" + names.getOrDefault(r.configuration(), "?"))
                            .sorted()
                            .collect(Collectors.joining(","));
                    System.out.println(names.get(cf) + ":" + m.name() + " -> " + reads);
                });
            }
            String report = System.getProperty(REPORT);
            if (report != null) {
                System.out.println("REPORT=" + report);
            }
        }

        private static Configuration resolve(Path dir, Configuration parent) {
            ModuleFinder finder = ModuleFinder.of(dir);
            Set<String> roots = new LinkedHashSet<>();
            for (ModuleReference ref : finder.findAll()) {
                roots.add(ref.descriptor().name());
            }
            return parent.resolveAndBind(finder, ModuleFinder.of(), roots);
        }
    }
}
