package com.y271727uy.frmc.forgeturbo.modlauncher;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import static org.junit.jupiter.api.Assertions.*;

class ClassFileInspectorTest {

    private static byte[] makeClass(int version, int access, String internalName, String superName, String[] interfaces,
                                    java.util.function.Consumer<ClassWriter> customizer) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(version, access, internalName, null, superName, interfaces);
        if (customizer != null) {
            customizer.accept(cw);
        }
        cw.visitEnd();
        return cw.toByteArray();
    }

    @Test
    void parsesBasicMetadataAndNestHost() {
        byte[] bytes = makeClass(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/Outer$Inner",
                "com/example/Base", new String[]{"com/example/IfaceA", "com/example/IfaceB"},
                cw -> cw.visitNestHost("com/example/Outer"));

        ClassFileInspector cf = ClassFileInspector.inspect(bytes, true, "DEDICATED_SERVER");
        assertTrue(cf.valid);
        assertEquals(61, cf.major);
        assertEquals(0, cf.minor);
        assertEquals("com.example.Outer$Inner", cf.binaryName);
        assertEquals("com.example.Base", cf.superName);
        assertArrayEquals(new String[]{"com.example.Base", "com.example.IfaceA", "com.example.IfaceB"},
                cf.directSupertypes());
        assertEquals("com.example.Outer", cf.nestHost);
        assertFalse(cf.hasForgePluginTriggers());
        assertTrue(ClassFileInspector.passesDistCleaner(cf, cf));
    }

    @Test
    void checksCrossJavaVersionsAndPreviewAndLegacyAscii() {
        byte[] v17 = makeClass(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/V17", "java/lang/Object", null, null);
        byte[] v21 = makeClass(Opcodes.V21, Opcodes.ACC_PUBLIC, "com/example/V21", "java/lang/Object", null, null);
        byte[] v25Preview = makeClass(69 | (0xFFFF << 16), Opcodes.ACC_PUBLIC, "com/example/V25P", "java/lang/Object", null, null);

        ClassFileInspector i17 = ClassFileInspector.inspect(v17, false, null);
        ClassFileInspector i21 = ClassFileInspector.inspect(v21, false, null);
        ClassFileInspector i25p = ClassFileInspector.inspect(v25Preview, false, null);

        assertTrue(i17.passesVersionCheck(61, false));
        assertFalse(i21.passesVersionCheck(61, false));
        assertTrue(i21.passesVersionCheck(65, false));
        assertFalse(i25p.passesVersionCheck(69, false));
        assertTrue(i25p.passesVersionCheck(69, true));
        assertFalse(i25p.passesVersionCheck(70, true));

        byte[] oldNonAscii = makeClass(Opcodes.V1_4, Opcodes.ACC_PUBLIC, "com/example/Old", "java/lang/Object", null,
                cw -> cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL,
                        "LABEL", "Ljava/lang/String;", null, "中文").visitEnd());
        ClassFileInspector iOld = ClassFileInspector.inspect(oldNonAscii, false, null);
        assertTrue(iOld.valid);
        assertFalse(iOld.allUtf8Ascii);
        assertFalse(iOld.passesLegacyAsciiCheck());
    }

    @Test
    void detectsForgePluginTriggers() {
        byte[] enumBytes = makeClass(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_ENUM,
                "com/example/MyEnum", "java/lang/Enum", null, null);
        assertTrue(ClassFileInspector.inspect(enumBytes, false, null).hasForgePluginTriggers());

        byte[] capSub = makeClass(Opcodes.V17, Opcodes.ACC_PUBLIC,
                "com/example/MyCap", "net/minecraftforge/common/capabilities/CapabilityToken", null, null);
        assertTrue(ClassFileInspector.inspect(capSub, false, null).hasForgePluginTriggers());

        byte[] holder = makeClass(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/Holders", "java/lang/Object", null, cw -> {
            FieldVisitor fv = cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL,
                    "THING", "Ljava/lang/Object;", null, null);
            fv.visitAnnotation(ClassFileInspector.FORGE_OBJECT_HOLDER, true).visitEnd();
            fv.visitEnd();
        });
        assertTrue(ClassFileInspector.inspect(holder, false, null).hasForgePluginTriggers());

        byte[] subscriber = makeClass(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/Sub", "java/lang/Object", null, cw -> {
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_STATIC, "onTick", "()V", null, null);
            mv.visitAnnotation(ClassFileInspector.FORGE_SUBSCRIBE_EVENT, true).visitEnd();
            mv.visitCode();
            mv.visitInsn(Opcodes.RETURN);
            mv.visitMaxs(0, 0);
            mv.visitEnd();
        });
        assertTrue(ClassFileInspector.inspect(subscriber, false, null).hasForgePluginTriggers());

        byte[] eventBase = makeClass(Opcodes.V17, Opcodes.ACC_PUBLIC,
                "net/minecraftforge/eventbus/api/Event", "java/lang/Object", null, null);
        assertTrue(ClassFileInspector.inspect(eventBase, false, null).hasForgePluginTriggers());
    }

    @Test
    void handlesDistCleanerOnlyInRulesAccurately() {
        byte[] memberClient = makeClass(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/ClientMember", "java/lang/Object", null, cw -> {
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "render", "()V", null, null);
            AnnotationVisitor av = mv.visitAnnotation(ClassFileInspector.FORGE_ONLY_IN, true);
            av.visitEnum("value", ClassFileInspector.FORGE_DIST, "CLIENT");
            av.visitEnd();
            mv.visitCode();
            mv.visitInsn(Opcodes.RETURN);
            mv.visitMaxs(0, 0);
            mv.visitEnd();
        });
        ClassFileInspector fastClient = ClassFileInspector.inspect(memberClient, false, "DEDICATED_SERVER");
        ClassFileInspector fullClient = ClassFileInspector.inspect(memberClient, true, "DEDICATED_SERVER");
        assertTrue(fastClient.mentionsOnlyIn);
        assertTrue(ClassFileInspector.passesDistCleaner(fastClient, fullClient));

        ClassFileInspector fastServer = ClassFileInspector.inspect(memberClient, false, "CLIENT");
        assertFalse(ClassFileInspector.passesDistCleaner(fastServer, null));

        byte[] memberServer = makeClass(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/ServerMember", "java/lang/Object", null, cw -> {
            FieldVisitor fv = cw.visitField(Opcodes.ACC_PUBLIC, "x", "I", null, null);
            AnnotationVisitor av = fv.visitAnnotation(ClassFileInspector.FORGE_ONLY_IN, true);
            av.visitEnum("value", ClassFileInspector.FORGE_DIST, "DEDICATED_SERVER");
            av.visitEnd();
            fv.visitEnd();
        });
        ClassFileInspector fServ = ClassFileInspector.inspect(memberServer, false, "DEDICATED_SERVER");
        assertFalse(ClassFileInspector.passesDistCleaner(fServ, null));

        byte[] classClient = makeClass(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/ClassClient", "java/lang/Object", null, cw -> {
            AnnotationVisitor av = cw.visitAnnotation(ClassFileInspector.FORGE_ONLY_IN, true);
            av.visitEnum("value", ClassFileInspector.FORGE_DIST, "CLIENT");
            av.visitEnd();
        });
        ClassFileInspector fCls = ClassFileInspector.inspect(classClient, false, "DEDICATED_SERVER");
        ClassFileInspector dCls = ClassFileInspector.inspect(classClient, true, "DEDICATED_SERVER");
        assertTrue(dCls.classHasOnlyIn);
        assertFalse(ClassFileInspector.passesDistCleaner(fCls, dCls));

        byte[] malformed = makeClass(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/BadOnlyIn", "java/lang/Object", null, cw -> {
            FieldVisitor fv = cw.visitField(Opcodes.ACC_PUBLIC, "x", "I", null, null);
            AnnotationVisitor av = fv.visitAnnotation(ClassFileInspector.FORGE_ONLY_IN, true);
            av.visitEnum("value", ClassFileInspector.FORGE_DIST, "CLIENT");
            av.visit("extra", "oops");
            av.visitEnd();
            fv.visitEnd();
        });
        ClassFileInspector fBad = ClassFileInspector.inspect(malformed, false, "DEDICATED_SERVER");
        ClassFileInspector dBad = ClassFileInspector.inspect(malformed, true, "DEDICATED_SERVER");
        assertTrue(dBad.memberOnlyInMalformed);
        assertFalse(ClassFileInspector.passesDistCleaner(fBad, dBad));
    }

    @Test
    void rejectsTruncatedOrGarbageBytesSafely() {
        assertFalse(ClassFileInspector.inspect(null, false, null).valid);
        assertFalse(ClassFileInspector.inspect(new byte[]{1, 2, 3}, false, null).valid);
        assertFalse(ClassFileInspector.inspect(new byte[]{(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 61, 0, 5}, true, null).valid);
    }
}
