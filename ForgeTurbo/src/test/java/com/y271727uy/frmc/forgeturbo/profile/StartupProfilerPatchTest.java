package com.y271727uy.frmc.forgeturbo.profile;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.util.CheckClassAdapter;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class StartupProfilerPatchTest {
 static byte[] fixture(){var w=new ClassWriter(0);w.visit(Opcodes.V17,Opcodes.ACC_PUBLIC,"net/minecraftforge/fml/DeferredWorkQueue",null,"java/lang/Object",null);var ctor=w.visitMethod(Opcodes.ACC_PUBLIC,"<init>","()V",null,null);ctor.visitCode();ctor.visitVarInsn(Opcodes.ALOAD,0);ctor.visitMethodInsn(Opcodes.INVOKESPECIAL,"java/lang/Object","<init>","()V",false);ctor.visitInsn(Opcodes.RETURN);ctor.visitMaxs(1,1);ctor.visitEnd();var m=w.visitMethod(Opcodes.ACC_PUBLIC,"runTasks","()V",null,null);m.visitCode();m.visitInsn(Opcodes.RETURN);m.visitMaxs(0,1);m.visitEnd();w.visitEnd();return w.toByteArray();}
 @Test void patchesAndVerifies(){byte[] out=StartupProfilerPatch.patch(fixture());assertNotNull(out);var e=new StringWriter();CheckClassAdapter.verify(new ClassReader(out),getClass().getClassLoader(),false,new PrintWriter(e));assertEquals("",e.toString().trim());}
 @Test void unknownClassIsUntouched(){var w=new ClassWriter(0);w.visit(Opcodes.V17,Opcodes.ACC_PUBLIC,"x/Unknown",null,"java/lang/Object",null);w.visitEnd();assertNull(StartupProfilerPatch.patch(w.toByteArray()));}
}
