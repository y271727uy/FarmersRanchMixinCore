package com.y271727uy.frmc.forgeturbo;

import java.nio.file.*;
import java.util.Properties;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.*;
import static org.junit.jupiter.api.Assertions.*;

class SmoothBootPatchTest {
    @TempDir Path dir;
    @Test void overridesAndInvalidOptions() throws Exception {
        Path file = Files.createDirectories(dir.resolve("config")).resolve("smoothboot.json");
        Files.writeString(file, """
            {"threadPriority":{"io":1,"game":15,"modLoading":1},"threadCount":{"resourceReload":8}}
            """);
        var props = new Properties();
        props.setProperty("frmc.smoothboot.modLoading", "6");
        var cfg = SmoothBootSettings.load(dir, props, x -> {});
        assertEquals(1,cfg.io()); assertEquals(0,cfg.game()); assertEquals(6,cfg.mod());
        assertEquals(8,cfg.reloadCount()); assertEquals(0,cfg.modCount());
        Files.writeString(file,"{");
        assertEquals(0,SmoothBootSettings.load(dir,new Properties(),x -> {}).io());
    }
    public static class Fixture {
        public static ForkJoinWorkerThread newForkJoinWorkerThread(ForkJoinPool pool) {
            var worker = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
            worker.setName("kept");
            worker.setContextClassLoader(Thread.currentThread().getContextClassLoader());
            return worker;
        }
    }
    @Test void preservesOriginalWorker() throws Exception {
        var reader = new ClassReader(Fixture.class.getName());
        var writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9,writer) {
            @Override public void visit(int v,int a,String n,String sig,String parent,String[] itf) {
                super.visit(v,a,SmoothBootPatch.MOD,sig,parent,itf);
            }
        },0);
        var props = new Properties();
        props.setProperty("frmc.smoothboot.modLoading","3");
        var patch = new SmoothBootPatch(SmoothBootSettings.load(dir,props,x -> {}));
        byte[] b = patch.patch(writer.toByteArray());
        assertNotNull(b);
        Class<?> type = new ClassLoader() { Class<?> create() { return defineClass(null,b,0,b.length); } }.create();
        var pool = new ForkJoinPool(2);
        try {
            var w = (Thread)type.getMethod("newForkJoinWorkerThread",ForkJoinPool.class).invoke(null,pool);
            assertEquals(3,w.getPriority()); assertEquals("kept",w.getName());
            assertSame(Thread.currentThread().getContextClassLoader(),w.getContextClassLoader());
        } finally { pool.shutdownNow(); }
        assertNull(new SmoothBootPatch(SmoothBootSettings.load(dir,new Properties(),x -> {})).patch(writer.toByteArray()));
    }
}
