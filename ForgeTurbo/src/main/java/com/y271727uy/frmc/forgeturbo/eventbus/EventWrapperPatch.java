package com.y271727uy.frmc.forgeturbo.eventbus;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;

/**
 * 给 {@code net.minecraftforge.eventbus.ModLauncherFactory.createWrapper(Method)} 开头加上：
 * <pre>
 * if (hook instanceof BiFunction f &amp;&amp; f.apply(this, method) instanceof Class c) return c;
 * </pre>
 * 钩子见 {@link FastEventWrappers}。只改方法体、不加成员，attach 模式下也能 retransform。
 * eventbus 在 MC-BOOTSTRAP 层，Mixin 改不到它（FastEvent 在 1.20.1 失效的原因），agent 可以。
 */
public final class EventWrapperPatch implements ClassFileTransformer {
    static final String TARGET = "net/minecraftforge/eventbus/ModLauncherFactory";
    static final String TARGET_DOTTED = "net.minecraftforge.eventbus.ModLauncherFactory";
    private static final String METHOD = "createWrapper";
    private static final String DESC = "(Ljava/lang/reflect/Method;)Ljava/lang/Class;";

    private final Instrumentation inst;
    private volatile boolean done;

    private EventWrapperPatch(Instrumentation inst) {
        this.inst = inst;
    }

    public static void install(Instrumentation inst, boolean premain) throws Exception {
        FastEventWrappers hook = new FastEventWrappers();
        Hooks.register(FastEventWrappers.HOOK_KEY, hook);
        EventWrapperPatch patch = new EventWrapperPatch(inst);
        inst.addTransformer(patch, !premain);
        if (!premain) {
            for (Class<?> c : inst.getAllLoadedClasses()) {
                if (TARGET_DOTTED.equals(c.getName()) && inst.isModifiableClass(c)) {
                    inst.retransformClasses(c);
                }
            }
        }
    }

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain protectionDomain, byte[] classfileBuffer) {
        if (done || !TARGET.equals(className)) {
            return null;
        }
        try {
            byte[] patched = patch(classfileBuffer);
            ForgeTurboCore.log(patched != null
                    ? "patched eventbus ModLauncherFactory.createWrapper"
                    : "eventbus ModLauncherFactory.createWrapper shape not recognised, left untouched");
            if (patched != null) {
                done = true;
                inst.removeTransformer(this);
            }
            return patched;
        } catch (Throwable t) {
            ForgeTurboCore.log("failed to patch eventbus ModLauncherFactory.createWrapper, left untouched: " + t);
            return null;
        }
    }

    /** @return 改写后的字节；找不到方法时返回 null（不改） */
    public static byte[] patch(byte[] original) {
        ClassReader reader = new ClassReader(original);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        boolean[] found = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                if (!METHOD.equals(name) || !DESC.equals(descriptor) || (access & Opcodes.ACC_STATIC) != 0) {
                    return mv;
                }
                found[0] = true;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        emitShortcut(this);
                    }
                };
            }
        }, ClassReader.EXPAND_FRAMES);
        return found[0] ? writer.toByteArray() : null;
    }

    /** 只用操作数栈；帧按入口局部变量 {this, Method} 给出。 */
    private static void emitShortcut(MethodVisitor mv) {
        Object[] locals = {TARGET, "java/lang/reflect/Method"};
        Label pop = new Label();
        Label proceed = new Label();
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;", false);
        mv.visitLdcInsn(FastEventWrappers.HOOK_KEY);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/util/Properties", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
        mv.visitInsn(Opcodes.DUP);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, "java/util/function/BiFunction");
        mv.visitJumpInsn(Opcodes.IFEQ, pop);
        mv.visitTypeInsn(Opcodes.CHECKCAST, "java/util/function/BiFunction");
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/function/BiFunction", "apply",
                "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", true);
        mv.visitInsn(Opcodes.DUP);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, "java/lang/Class");
        mv.visitJumpInsn(Opcodes.IFEQ, pop);
        mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Class");
        mv.visitInsn(Opcodes.ARETURN);
        mv.visitLabel(pop);
        mv.visitFrame(Opcodes.F_NEW, 2, locals, 1, new Object[]{"java/lang/Object"});
        mv.visitInsn(Opcodes.POP);
        mv.visitLabel(proceed);
        mv.visitFrame(Opcodes.F_NEW, 2, locals, 0, new Object[0]);
        mv.visitInsn(Opcodes.NOP);
    }
}
