package com.y271727uy.frmc.forgeturbo.hook;

import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 被改写的 Forge 类与核心之间的桥。
 * <p>
 * fmlloader / modlauncher 由 BootstrapLauncher 的类加载器加载，看不到核心（入口 jar 的内存类加载器）里的类，
 * 所以注入的字节码不直接调用核心，而是从 {@link System#getProperties()} 取出核心放进去的钩子对象，
 * 只通过 JDK 接口（{@code java.util.function.*}）调用。任何类加载器、任何模块都能访问，不需要打开模块。
 * <p>
 * 注意：钩子是非 String 的属性值。为减小对“遍历系统属性并强转 String”的代码的影响，
 * 每个钩子在它负责的阶段结束后必须 {@link #unregister} 掉。
 * 注入代码对钩子缺失/类型不对是容错的：此时走原逻辑。
 */
public final class Hooks {
    public static final String PREFIX = "forgeturbo.hook.";
    /** 统计报告（String），由 PLUGIN 层那份核心在语言提供器阶段写进 log4j 日志后删除。 */
    public static final String REPORT_PREFIX = "forgeturbo.report.";

    private Hooks() {
    }

    public static void register(String key, Object hook) {
        System.getProperties().put(key, hook);
    }

    public static void unregister(String key, Object hook) {
        System.getProperties().remove(key, hook);
    }

    public static void report(String name, String text) {
        System.setProperty(REPORT_PREFIX + name, text);
    }

    /**
     * 在方法开头注入：{@code if (hook instanceof Predicate p && p.test(local[argSlot])) return;}
     * <p>
     * 只适用于返回 void、参数槽 argSlot 为引用类型的方法；调用方给出方法入口处的局部变量类型（F_NEW 帧用）。
     * 读类时必须用 {@code ClassReader.EXPAND_FRAMES}。
     */
    public static void emitPredicateGuard(MethodVisitor mv, String key, int argSlot, Object[] entryLocals) {
        Label notHook = new Label();
        Label proceed = new Label();
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;", false);
        mv.visitLdcInsn(key);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/util/Properties", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
        mv.visitInsn(Opcodes.DUP);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, "java/util/function/Predicate");
        mv.visitJumpInsn(Opcodes.IFEQ, notHook);
        mv.visitTypeInsn(Opcodes.CHECKCAST, "java/util/function/Predicate");
        mv.visitVarInsn(Opcodes.ALOAD, argSlot);
        mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/function/Predicate", "test", "(Ljava/lang/Object;)Z", true);
        mv.visitJumpInsn(Opcodes.IFEQ, proceed);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitLabel(notHook);
        mv.visitFrame(Opcodes.F_NEW, entryLocals.length, entryLocals, 1, new Object[]{"java/lang/Object"});
        mv.visitInsn(Opcodes.POP);
        mv.visitLabel(proceed);
        mv.visitFrame(Opcodes.F_NEW, entryLocals.length, entryLocals, 0, new Object[0]);
        // 隔开：原方法第一条指令若也有帧，不能和上面的帧落在同一偏移
        mv.visitInsn(Opcodes.NOP);
    }
}
