package com.y271727uy.frmc.forgeturbo.securejarhandler;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.lang.instrument.*;
import java.security.ProtectionDomain;
import java.util.Arrays;
import static org.objectweb.asm.Opcodes.*;

/** Substitute only the known ModernFix regular-file walk, before any nodes are inserted. */
public final class ResourceIndexPatch implements ClassFileTransformer {
    static final String TARGET = "org/embeddedt/modernfix/resources/PackResourcesCacheEngine";
    private static final String NODE = TARGET + "$Node";
    private static final String PRED = "(Ljava/nio/file/Path;Ljava/nio/file/attribute/BasicFileAttributes;)Z";
    private static final String FIND = "(Ljava/nio/file/Path;ILjava/util/function/BiPredicate;[Ljava/nio/file/FileVisitOption;)Ljava/util/stream/Stream;";

    public static void install(Instrumentation inst) {
        var index = new ResourceIndex();
        var patch = new ResourceIndexPatch();
        index.start();
        try {
            inst.addTransformer(patch, inst.isRetransformClassesSupported());
            for (Class<?> c : inst.getAllLoadedClasses()) {
                if (c.getName().equals(TARGET.replace('/', '.')) && inst.isRetransformClassesSupported()
                        && inst.isModifiableClass(c)) inst.retransformClasses(c);
            }
        } catch (Exception | LinkageError e) {
            inst.removeTransformer(patch);
            index.run();
            throw new IllegalStateException(e);
        }
    }

    @Override public byte[] transform(ClassLoader loader, String name, Class<?> redef, ProtectionDomain domain, byte[] bytes) {
        if (!TARGET.equals(name)) return null;
        try {
            byte[] result = patch(bytes);
            ForgeTurboCore.log("resourceIndex: ModernFix " + (result == null ? "unsupported, using Files.find" : "walk patched"));
            return result;
        } catch (RuntimeException | LinkageError ex) {
            ForgeTurboCore.log("resourceIndex: original walk retained: " + ex);
            return null;
        }
    }

    private static AbstractInsnNode[] code(MethodNode method) {
        return Arrays.stream(method.instructions.toArray()).filter(i -> i.getOpcode() >= 0).toArray(AbstractInsnNode[]::new);
    }

    static byte[] patch(byte[] bytes) {
        var c = new ClassNode();
        new ClassReader(bytes).accept(c,ClassReader.EXPAND_FRAMES);
        if (!TARGET.equals(c.name)) return null;
        MethodNode walk = null;
        boolean regular = false;
        for (MethodNode m : c.methods) {
            if ((m.access & ACC_STATIC) == 0) continue;
            if (m.name.equals("lambda$new$4") && m.desc.equals("(Ljava/nio/file/Path;L" + NODE + ";)V")) walk = m;
            if (m.name.equals("lambda$new$0") && m.desc.equals(PRED)) {
                var p = code(m);
                regular = p.length == 3 && p[0] instanceof VarInsnNode v && v.var == 1 && v.getOpcode() == ALOAD
                        && p[1] instanceof MethodInsnNode call && call.owner.equals("java/nio/file/attribute/BasicFileAttributes")
                        && call.name.equals("isRegularFile") && call.desc.equals("()Z") && p[2].getOpcode() == IRETURN;
            }
        }
        if (!regular || walk == null) return null;
        var a = code(walk);
        if (a.length < 7 || !(a[0] instanceof VarInsnNode root) || root.getOpcode() != ALOAD || root.var != 0
                || !(a[1] instanceof LdcInsnNode depth) || !Integer.valueOf(Integer.MAX_VALUE).equals(depth.cst)
                || !(a[2] instanceof InvokeDynamicInsnNode indy) || indy.bsmArgs.length < 2
                || !(indy.bsmArgs[1] instanceof Handle h) || !h.getOwner().equals(TARGET)
                || !h.getName().equals("lambda$new$0") || !h.getDesc().equals(PRED)
                || a[3].getOpcode() != ICONST_0 || a[4].getOpcode() != ANEWARRAY
                || !(a[5] instanceof MethodInsnNode find) || !find.owner.equals("java/nio/file/Files")
                || !find.name.equals("find") || !find.desc.equals(FIND) || a[6].getOpcode() != ASTORE) return null;
        var fallback = new LabelNode();
        var use = new LabelNode();
        var hook = new InsnList();
        hook.add(new MethodInsnNode(INVOKESTATIC,"java/lang/System","getProperties","()Ljava/util/Properties;",false));
        hook.add(new LdcInsnNode(ResourceIndex.KEY));
        hook.add(new MethodInsnNode(INVOKEVIRTUAL,"java/util/Properties","get","(Ljava/lang/Object;)Ljava/lang/Object;",false));
        hook.add(new InsnNode(DUP));
        hook.add(new TypeInsnNode(INSTANCEOF,"java/util/function/Function"));
        hook.add(new JumpInsnNode(IFEQ,fallback));
        hook.add(new TypeInsnNode(CHECKCAST,"java/util/function/Function"));
        hook.add(new VarInsnNode(ALOAD,0));
        hook.add(new MethodInsnNode(INVOKEINTERFACE,"java/util/function/Function","apply","(Ljava/lang/Object;)Ljava/lang/Object;",true));
        hook.add(new InsnNode(DUP));
        hook.add(new TypeInsnNode(INSTANCEOF,"java/util/stream/Stream"));
        hook.add(new JumpInsnNode(IFEQ,fallback));
        hook.add(new TypeInsnNode(CHECKCAST,"java/util/stream/Stream"));
        hook.add(new JumpInsnNode(GOTO,use));
        Object[] locals = {"java/nio/file/Path",NODE};
        hook.add(fallback);
        hook.add(new FrameNode(F_NEW,2,locals,1,new Object[]{"java/lang/Object"}));
        hook.add(new InsnNode(POP));
        walk.instructions.insertBefore(a[0],hook);
        walk.instructions.insert(find,use);
        walk.instructions.insert(use,new FrameNode(F_NEW,2,locals,1,new Object[]{"java/util/stream/Stream"}));
        var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(writer);
        return writer.toByteArray();
    }
}
