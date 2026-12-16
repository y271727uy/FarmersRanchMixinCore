package com.y271727uy.frmc.forgeturbo.profile;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.*;
import java.nio.file.*;
import java.lang.reflect.InvocationTargetException;
import static org.junit.jupiter.api.Assertions.*;
import static org.objectweb.asm.Opcodes.*;

class ConfigTimingTest {
    @TempDir Path dir;
    static final String CFG = "net/minecraftforge/fml/config/ModConfig";
    static final class Loader extends ClassLoader {
        Class<?> define(byte[] bytes) { return defineClass(null,bytes,0,bytes.length); }
    }
    public static class Config {
        public RuntimeException failure;
        public String calls = "";
        public String getModId() { return "testmod"; }
        public void setConfigData() { calls += "apply "; }
        public void fireEvent() { calls += "event "; }
        public void save() { calls += "save"; if (failure != null) throw failure; }
    }
    private static byte[] fixture(boolean config) {
        var cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        String parent = config ? Type.getInternalName(Config.class) : "java/lang/Object";
        cw.visit(V17,ACC_PUBLIC,config ? CFG : StartupProfilerPatch.TRACKER,null,parent,null);
        var m=cw.visitMethod(ACC_PUBLIC,"<init>","()V",null,null);
        m.visitCode(); m.visitVarInsn(ALOAD,0); m.visitMethodInsn(INVOKESPECIAL,parent,"<init>","()V",false);
        m.visitInsn(RETURN); m.visitMaxs(0,0); m.visitEnd();
        if (!config) {
            m=cw.visitMethod(ACC_PUBLIC,"openConfig","(L"+CFG+";Ljava/nio/file/Path;)V",null,null);
            m.visitCode();
            for(String name : new String[]{"setConfigData","fireEvent","save"}) {
                m.visitVarInsn(ALOAD,1); m.visitMethodInsn(INVOKEVIRTUAL,CFG,name,"()V",false);
            }
            m.visitInsn(RETURN); m.visitMaxs(0,0); m.visitEnd();
        }
        cw.visitEnd(); return cw.toByteArray();
    }
    @Test void preservesSaveAndExceptions() throws Exception {
        var loader = new Loader();
        var config = loader.define(fixture(true));
        var tracker = loader.define(StartupProfilerPatch.patch(fixture(false)));
        var open = tracker.getMethod("openConfig",config,Path.class);
        var owner = tracker.getConstructor().newInstance();
        var profiler = new StartupProfiler(dir);
        assertNull(System.getProperties().putIfAbsent(StartupProfiler.KEY,profiler));
        try {
            Config c = (Config) config.getConstructor().newInstance();
            open.invoke(owner,c,dir);
            assertEquals("apply event save",c.calls);
            c.failure = new IllegalStateException();
            assertSame(c.failure,assertThrows(InvocationTargetException.class,()->open.invoke(owner,c,dir)).getCause());
        } finally { profiler.run(); }
        String report=Files.readString(dir.resolve("logs/forgeturbo-startup-profile.txt"));
        for (String part : new String[]{"read","apply","event","save"}) assertTrue(report.contains("[config "+part+"]"));
        assertTrue(report.contains("testmod count=2"));
        assertEquals(1,report.lines().filter(s->s.contains("failures=1")).count());
    }
    @Test void disabledLeavesTrackerAlone() {
        String key="forgeturbo.fastConfigLoad";
        String previous=System.setProperty(key,"false");
        try { assertNull(StartupProfilerPatch.patch(fixture(false))); }
        finally { if(previous==null) System.clearProperty(key); else System.setProperty(key,previous); }
    }
}
