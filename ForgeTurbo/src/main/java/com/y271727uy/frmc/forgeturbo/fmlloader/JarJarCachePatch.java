package com.y271727uy.frmc.forgeturbo.fmlloader;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

import static org.objectweb.asm.Opcodes.*;

/** 只包装 Forge 传入 JarSelector 的 this::loadModFileFrom，不改变依赖选择或元数据读取。 */
public final class JarJarCachePatch implements ClassFileTransformer {
    static final String TARGET = "net/minecraftforge/fml/loading/moddiscovery/JarInJarDependencyLocator";
    private static final String SELECTOR = "net/minecraftforge/jarjar/selection/JarSelector";
    private static final String FN = "java/util/function/Function";
    private static final String BI = "java/util/function/BiFunction";
    private final Instrumentation inst;

    public JarJarCachePatch(Instrumentation inst) {
        this.inst = inst;
    }

    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> redefined,
                            ProtectionDomain domain, byte[] bytes) {
        if (!TARGET.equals(name) || redefined != null) return null;
        try {
            byte[] result = patch(bytes);
            if (result == null) {
                ForgeTurboCore.log("jarJarCache skipped: unknown JarInJarDependencyLocator");
            } else {
                Function<BiFunction<Object, Path, Optional<?>>, JarJarCache> factory = JarJarCache::new;
                Hooks.register(JarJarCache.KEY, factory);
            }
            return result;
        } catch (Throwable e) {
            ForgeTurboCore.log("jarJarCache skipped: " + e);
            return null;
        } finally {
            inst.removeTransformer(this);
        }
    }

    static byte[] patch(byte[] bytes) {
        var reader = new ClassReader(bytes);
        if (!TARGET.equals(reader.getClassName())) return null;
        var node = new ClassNode();
        reader.accept(node, 0);
        for (MethodNode m : node.methods) {
            if (!m.name.equals("scanMods") || !m.desc.equals("(Ljava/lang/Iterable;)Ljava/util/List;")) continue;
            InvokeDynamicInsnNode producer = null;
            MethodInsnNode select = null;
            for (var insn : m.instructions) {
                if (insn instanceof InvokeDynamicInsnNode indy && indy.desc.equals("(L" + TARGET + ";)L" + BI + ";")
                        && indy.bsmArgs.length == 3 && indy.bsmArgs[1] instanceof Handle h
                        && h.getOwner().equals(TARGET) && h.getName().equals("loadModFileFrom")
                        && h.getDesc().equals("(Lnet/minecraftforge/forgespi/locating/IModFile;Ljava/nio/file/Path;)Ljava/util/Optional;")) {
                    if (producer != null) return null;
                    producer = indy;
                }
                if (insn instanceof MethodInsnNode call && call.getOpcode() == INVOKESTATIC
                        && call.owner.equals(SELECTOR) && call.name.equals("detectAndSelect")
                        && call.desc.equals("(Ljava/util/List;L" + BI + ";L" + BI + ";L" + FN + ";L" + FN + ";)Ljava/util/List;")) {
                    if (producer == null || select != null) return null;
                    select = call;
                }
            }
            if (select == null) return null;

            // 栈上保留 sources、resourceReader、sourceProducer。无钩子时不替换 sourceProducer。
            int report = m.maxLocals++;
            MethodNode wrap = new MethodNode();
            Label original = new Label(), done = new Label();
            wrap.visitInsn(ACONST_NULL);
            wrap.visitVarInsn(ASTORE, report);
            wrap.visitMethodInsn(INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;", false);
            wrap.visitLdcInsn(JarJarCache.KEY);
            wrap.visitMethodInsn(INVOKEVIRTUAL, "java/util/Properties", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
            wrap.visitInsn(DUP);
            wrap.visitTypeInsn(INSTANCEOF, FN);
            wrap.visitJumpInsn(IFEQ, original);
            wrap.visitTypeInsn(CHECKCAST, FN);
            wrap.visitInsn(SWAP);
            wrap.visitMethodInsn(INVOKEINTERFACE, FN, "apply", "(Ljava/lang/Object;)Ljava/lang/Object;", true);
            wrap.visitInsn(DUP);
            wrap.visitTypeInsn(CHECKCAST, "java/lang/Runnable");
            wrap.visitVarInsn(ASTORE, report);
            wrap.visitTypeInsn(CHECKCAST, BI);
            wrap.visitJumpInsn(GOTO, done);
            wrap.visitLabel(original);
            wrap.visitInsn(POP);
            wrap.visitLabel(done);
            m.instructions.insert(producer, wrap.instructions);

            // 失败时让异常沿原调用链传播，缓存随栈帧一起释放。
            MethodNode finish = new MethodNode();
            Label skip = new Label();
            finish.visitVarInsn(ALOAD, report);
            finish.visitJumpInsn(IFNULL, skip);
            finish.visitVarInsn(ALOAD, report);
            finish.visitMethodInsn(INVOKEINTERFACE, "java/lang/Runnable", "run", "()V", true);
            finish.visitLabel(skip);
            m.instructions.insert(select, finish.instructions);
            var writer = new ClassWriter(reader, ClassWriter.COMPUTE_FRAMES);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }
}
