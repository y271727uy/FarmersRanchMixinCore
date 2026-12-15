package com.y271727uy.frmc.forgeturbo.mixin;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpcodeNamePatchTest {
    private static final String UTIL_PACKAGE = "org.spongepowered.asm.util.";

    private static byte[] read(String internalName) throws Exception {
        try (InputStream in = OpcodeNamePatchTest.class.getClassLoader().getResourceAsStream(internalName + ".class")) {
            assertNotNull(in, internalName);
            return in.readAllBytes();
        }
    }

    @Test
    void patchedClassVerifies() throws Exception {
        byte[] patched = OpcodeNamePatch.patch(read(OpcodeNamePatch.TARGET), OpcodeNamePatch.opcodeNames(Opcodes.class));
        assertNotNull(patched);
        StringWriter out = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(patched), getClass().getClassLoader(), false, new PrintWriter(out));
        assertEquals("", out.toString());
    }

    @Test
    void unknownShapeLeftUntouched() throws Exception {
        assertNull(OpcodeNamePatch.patch(read("org/spongepowered/asm/util/Constants"), OpcodeNamePatch.opcodeNames(Opcodes.class)));
        assertNull(OpcodeNamePatch.patch(read(OpcodeNamePatch.TARGET), new String[256]));
    }

    /** 改写后的 Bytecode（与同包类一起子优先加载）对每个值的结果与原方法完全相同。 */
    @Test
    void sameResultsAsOriginal() throws Exception {
        byte[] patched = OpcodeNamePatch.patch(read(OpcodeNamePatch.TARGET), OpcodeNamePatch.opcodeNames(Opcodes.class));
        ClassLoader parent = getClass().getClassLoader();
        ClassLoader child = new ClassLoader(parent) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                synchronized (getClassLoadingLock(name)) {
                    if (!name.startsWith(UTIL_PACKAGE)) {
                        return super.loadClass(name, resolve);
                    }
                    Class<?> c = findLoadedClass(name);
                    if (c == null) {
                        try {
                            byte[] bytes = name.equals(OpcodeNamePatch.TARGET_DOTTED) ? patched : read(name.replace('.', '/'));
                            c = defineClass(name, bytes, 0, bytes.length);
                        } catch (Exception e) {
                            throw new ClassNotFoundException(name, e);
                        }
                    }
                    return c;
                }
            }
        };
        Method original = Class.forName(OpcodeNamePatch.TARGET_DOTTED, true, parent).getMethod("getOpcodeName", int.class);
        Class<?> patchedClass = Class.forName(OpcodeNamePatch.TARGET_DOTTED, true, child);
        assertTrue(patchedClass.getClassLoader() == child);
        Method fast = patchedClass.getMethod("getOpcodeName", int.class);
        int named = 0;
        for (int opcode = -3; opcode < 300; opcode++) {
            Object expected = original.invoke(null, opcode);
            assertEquals(expected, fast.invoke(null, opcode), "opcode " + opcode);
            if (!String.valueOf(opcode).equals(expected) && !"UNKNOWN".equals(expected)) {
                named++;
            }
        }
        assertTrue(named >= 150, "named opcodes: " + named);
        assertEquals("INVOKEVIRTUAL", fast.invoke(null, Opcodes.INVOKEVIRTUAL));
    }
}
