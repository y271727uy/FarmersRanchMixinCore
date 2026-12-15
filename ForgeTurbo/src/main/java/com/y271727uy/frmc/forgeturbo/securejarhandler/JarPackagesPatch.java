package com.y271727uy.frmc.forgeturbo.securejarhandler;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;

/**
 * 给 {@code cpw.mods.jarhandling.impl.Jar.getPackages()} 开头加上：
 * <pre>
 * if (this.packages == null &amp;&amp; hook instanceof Function f &amp;&amp; f.apply(this.filesystem) instanceof Set s) this.packages = s;
 * </pre>
 * 之后原方法看到 packages 已有值就直接返回。只改方法体、不加成员，所以 attach 模式下也能 retransform。
 * <p>
 * 包列表在建 GAME 层时就全部算完；之后第一个由 TransformingClassLoader 加载的类到来时，钩子注销、transformer 移除并写报告。
 */
public final class JarPackagesPatch implements ClassFileTransformer {
    static final String TARGET = "cpw/mods/jarhandling/impl/Jar";
    static final String TARGET_DOTTED = "cpw.mods.jarhandling.impl.Jar";
    /** 第一个由 TransformingClassLoader 实例加载的类：GAME 层已建好，所有 jar 的包列表都已算完。类本身很早就被加载，不能用作标记。 */
    private static final String END_LOADER = "cpw.mods.modlauncher.TransformingClassLoader";
    private static final String METHOD = "getPackages";
    private static final String DESC = "()Ljava/util/Set;";
    private static final String PACKAGES = "packages";
    private static final String PACKAGES_DESC = "Ljava/util/Set;";
    private static final String FILESYSTEM = "filesystem";
    private static final String FILESYSTEM_DESC = "Lcpw/mods/niofs/union/UnionFileSystem;";

    private final FastJarPackages hook;
    private volatile boolean ended;
    private volatile boolean patched;

    private final Instrumentation inst;

    private JarPackagesPatch(Instrumentation inst, FastJarPackages hook) {
        this.inst = inst;
        this.hook = hook;
    }

    /** 注册钩子与 transformer；attach 模式下 Jar 早已加载，需要 retransform。 */
    public static void install(Instrumentation inst, boolean premain) throws Exception {
        FastJarPackages hook = new FastJarPackages(inst);
        JarPackagesPatch patch = new JarPackagesPatch(inst, hook);
        Hooks.register(FastJarPackages.HOOK_KEY, hook);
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
        if (ended) {
            return null;
        }
        if (loader != null && END_LOADER.equals(loader.getClass().getName())) {
            end();
            return null;
        }
        if (!TARGET.equals(className)) {
            return null;
        }
        try {
            byte[] patched = patch(classfileBuffer);
            this.patched |= patched != null;
            ForgeTurboCore.log(patched != null
                    ? "patched Jar.getPackages"
                    : "Jar.getPackages shape not recognised (SJH changed?), left untouched");
            return patched;
        } catch (Throwable t) {
            ForgeTurboCore.log("failed to patch Jar.getPackages, left untouched: " + t);
            return null;
        }
    }

    private void end() {
        if (ended) {
            return;
        }
        ended = true;
        inst.removeTransformer(this);
        Hooks.unregister(FastJarPackages.HOOK_KEY, hook);
        // 此时 log4j 还没接管 System.out：统计写进系统属性，由 FRMC 构造时写进日志
        Hooks.report("jarPackages", (patched ? "" : "Jar.getPackages was not patched; ") + hook.report());
        ForgeTurboCore.log(hook.report());
    }

    /** @return 改写后的字节；字段或方法形状不符时返回 null（不改） */
    public static byte[] patch(byte[] original) {
        ClassReader reader = new ClassReader(original);
        boolean[] fields = {false, false};
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                if ((access & Opcodes.ACC_STATIC) == 0) {
                    if (PACKAGES.equals(name) && PACKAGES_DESC.equals(descriptor) && (access & Opcodes.ACC_FINAL) == 0) {
                        fields[0] = true;
                    } else if (FILESYSTEM.equals(name) && FILESYSTEM_DESC.equals(descriptor)) {
                        fields[1] = true;
                    }
                }
                return null;
            }
        }, ClassReader.SKIP_CODE);
        if (!fields[0] || !fields[1]) {
            return null;
        }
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
                        emitPrefill(this);
                    }
                };
            }
        }, ClassReader.EXPAND_FRAMES);
        return found[0] ? writer.toByteArray() : null;
    }

    /** 只用操作数栈，不占局部变量；帧按入口局部变量 {this} 给出。 */
    private static void emitPrefill(MethodVisitor mv) {
        Object[] locals = {TARGET};
        Label pop = new Label();
        Label proceed = new Label();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, TARGET, PACKAGES, PACKAGES_DESC);
        mv.visitJumpInsn(Opcodes.IFNONNULL, proceed);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;", false);
        mv.visitLdcInsn(FastJarPackages.HOOK_KEY);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/util/Properties", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
        mv.visitInsn(Opcodes.DUP);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, "java/util/function/Function");
        mv.visitJumpInsn(Opcodes.IFEQ, pop);
        mv.visitTypeInsn(Opcodes.CHECKCAST, "java/util/function/Function");
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, TARGET, FILESYSTEM, FILESYSTEM_DESC);
        mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/function/Function", "apply", "(Ljava/lang/Object;)Ljava/lang/Object;", true);
        mv.visitInsn(Opcodes.DUP);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, "java/util/Set");
        mv.visitJumpInsn(Opcodes.IFEQ, pop);
        mv.visitTypeInsn(Opcodes.CHECKCAST, "java/util/Set");
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitInsn(Opcodes.SWAP);
        mv.visitFieldInsn(Opcodes.PUTFIELD, TARGET, PACKAGES, PACKAGES_DESC);
        mv.visitJumpInsn(Opcodes.GOTO, proceed);
        mv.visitLabel(pop);
        mv.visitFrame(Opcodes.F_NEW, 1, locals, 1, new Object[]{"java/lang/Object"});
        mv.visitInsn(Opcodes.POP);
        mv.visitLabel(proceed);
        mv.visitFrame(Opcodes.F_NEW, 1, locals, 0, new Object[0]);
        mv.visitInsn(Opcodes.NOP);
    }
}
