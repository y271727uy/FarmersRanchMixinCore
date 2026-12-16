package com.y271727uy.frmc.forgeturbo.profile;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;
import static org.junit.jupiter.api.Assertions.*;

class ProfileExecutionTest {
    @TempDir Path dir;
    String report() throws Exception { return Files.readString(dir.resolve("logs/forgeturbo-startup-profile.txt")); }

    @Test void nestedAndAsync() throws Exception {
        var p = new StartupProfiler(dir);
        p.apply(new Object[]{"queue wall","COMMON_SETUP"});
        p.apply(new Object[]{"task","demo"});
        p.apply(new Object[]{"fail"});
        p.apply(new Object[]{"exit"});
        var queue = new ArrayDeque<Runnable>();
        Executor deferred = queue::add;
        var args = p.apply(new Object[]{"reload",this,deferred,deferred,null});
        var future = new CompletableFuture<Void>();
        p.apply(new Object[]{"future",args[4],future});
        AtomicInteger calls = new AtomicInteger();
        ((Executor)args[2]).execute(calls::incrementAndGet);
        assertEquals(0,calls.get());
        queue.remove().run();
        RuntimeException expected = new RuntimeException();
        ((Executor)args[3]).execute(() -> {throw expected;});
        assertSame(expected,assertThrows(RuntimeException.class,queue.remove()::run));
        future.completeExceptionally(expected);
        assertSame(expected,assertThrows(CompletionException.class,future::join).getCause());
        p.run();
        String s=report();
        assertTrue(s.contains("deferred tasks COMMON_SETUP"),s);
        assertTrue(s.contains("demo count=1"));
        assertTrue(s.contains("reload completion") && s.contains("reload prepare") && s.contains("reload apply"));
        assertEquals(3,s.lines().filter(line->line.contains("failures=1")).count());
        assertEquals(1,calls.get());
        p.finish("timeout");
        assertEquals(s,report());
    }

    @Test void sameNameThreadsAndTimeout() throws Exception {
        var p=new StartupProfiler(dir);
        Runnable work=()->{p.apply(new Object[]{"construct","a"});p.apply(new Object[]{"exit"});};
        Thread a=new Thread(work,"worker-0"), b=new Thread(work,"worker-0");
        a.start(); b.start(); a.join(); b.join();
        p.finish("partial: timeout");
        assertTrue(report().contains("partial: timeout"));
        assertTrue(report().contains("threads=2"));
    }

    @Test void executePatchedAndAfterCleanup() throws Exception {
        var p = new StartupProfiler(dir);
        byte[] bytes = StartupProfilerPatch.patch(StartupProfilerPatchTest.fixture());
        assertNotNull(bytes);
        assertNull(StartupProfilerPatch.patch(bytes));
        var c = new ClassLoader(){Class<?> load(){return defineClass(null,bytes,0,bytes.length);}}.load();
        var run = c.getMethod("runTasks");
        var instance = c.getConstructor().newInstance();
        assertNull(System.getProperties().putIfAbsent(StartupProfiler.KEY,p));
        try {
            run.invoke(instance);
            p.run();
            run.invoke(instance);
            assertTrue(report().contains("unknown count=1"));
        } finally { p.run(); }
    }

    @Test void easyNpcProductionBytecode() throws Exception {
        String mods = System.getenv("FORGETURBO_TEST_MODS");
        Assumptions.assumeTrue(mods != null);
        Path jar = Path.of(mods, "easy_npc-forge-1.20.1-5.9.2.jar");
        Assumptions.assumeTrue(Files.isRegularFile(jar));
        try (var zip = new ZipFile(jar.toFile())) {
            for (String target : StartupProfilerPatch.OPTIONAL) {
                var bytes = zip.getInputStream(zip.getEntry(target + ".class")).readAllBytes();
                byte[] result = StartupProfilerPatch.patch(bytes);
                assertNotNull(result, target);
                assertNull(StartupProfilerPatch.patch(result));
                var node = new ClassNode();
                new ClassReader(result).accept(node, 0);
                var methods = new HashSet<String>();
                for (var method : node.methods) for (var insn : method.instructions) {
                    if (insn instanceof LdcInsnNode ldc && StartupProfiler.KEY.equals(ldc.cst)) {
                        new Analyzer<>(new BasicVerifier()).analyze(node.name, method);
                        methods.add(method.name);
                        break;
                    }
                }
                assertEquals(target.endsWith("DataFileHandler") ? Set.of("registerClientDataFiles")
                        : Set.of("registerCustomSkinData", "registerTextureFiles"), methods);
            }
        }
    }

    @Test void productionBytecode() throws Exception {
        String root = System.getenv("FORGETURBO_PROFILE_LIBS");
        Assumptions.assumeTrue(root != null);
        for (String target : StartupProfilerPatch.TARGETS) {
            String module = target.contains("javafmlmod") ? "javafmllanguage" : "fmlcore";
            String jar = target.startsWith("net/minecraft/") ? "net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar"
                    : "net/minecraftforge/"+module+"/1.20.1-47.4.29/"+module+"-1.20.1-47.4.29.jar";
            try (var zip = new ZipFile(Path.of(root,jar).toFile())) {
                byte[] result = StartupProfilerPatch.patch(zip.getInputStream(zip.getEntry(target+".class")).readAllBytes());
                assertNotNull(result,target);
                var node = new ClassNode();new ClassReader(result).accept(node,0);
                int matched=0;
                for (var method : node.methods) for(var insn:method.instructions) {
                    if(insn instanceof LdcInsnNode ldc && StartupProfiler.KEY.equals(ldc.cst)) {
                        new Analyzer<>(new BasicVerifier()).analyze(node.name,method);
                        matched++;break;
                    }
                }
                assertEquals(target.endsWith("Container") || target.endsWith("Queue") ? 2 : 1,matched,target);
            }
        }
    }
}
