package com.y271727uy.frmc.forgeturbo.fmlloader;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;

import static org.objectweb.asm.Opcodes.*;

/** Forge 47.4.29 / securejarhandler 2.1.10. */
public final class DiscoveryPatch implements ClassFileTransformer {
    static final String PROVIDER = "cpw/mods/niofs/union/UnionFileSystemProvider";
    static final String LOCATOR = "net/minecraftforge/fml/loading/moddiscovery/AbstractJarFileModLocator";
    static final String FOLDER = "net.minecraftforge.fml.loading.moddiscovery.ModsFolderLocator";
    private final ParallelDiscovery hook;
    private final Instrumentation inst;
    private final Class<?> provider;
    private volatile boolean guarded;

    private DiscoveryPatch(int threads, Instrumentation inst, Class<?> provider) {
        hook = new ParallelDiscovery(threads);
        this.inst = inst;
        this.provider = provider;
    }

    public static void install(Instrumentation inst) {
        int threads = Math.min(8, Integer.getInteger("forgeturbo.parallelModDiscovery.threads", 4));
        if (threads <= 1 || !inst.isRetransformClassesSupported()) return;
        try {
            Class<?> provider = Class.forName(PROVIDER.replace('/', '.'), false, ClassLoader.getSystemClassLoader());
            if (!inst.isModifiableClass(provider)) return;
            var patch = new DiscoveryPatch(threads, inst, provider);
            inst.addTransformer(patch, true);
            boolean ready = false;
            try {
                inst.retransformClasses(provider);
                ready = patch.guarded;
                if (!ready) ForgeTurboCore.log("parallelModDiscovery skipped: unknown UnionFileSystemProvider");
            } finally {
                if (!ready) inst.removeTransformer(patch);
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> redefined,
                            ProtectionDomain domain, byte[] bytes) {
        if (!PROVIDER.equals(name) && !LOCATOR.equals(name)) return null;
        try {
            if (PROVIDER.equals(name)) {
                if (redefined != provider) return null;
                byte[] changed = guardProvider(bytes);
                guarded = changed != null;
                return changed;
            }
            if (!guarded || redefined != null) return null;
            byte[] changed = patchLocator(bytes);
            if (changed != null) {
                Hooks.register(ParallelDiscovery.KEY, hook);
            } else {
                ForgeTurboCore.log("parallelModDiscovery skipped: unknown scanMods");
            }
            return changed;
        } catch (Throwable failure) {
            ForgeTurboCore.log("parallelModDiscovery skipped for " + name + ": " + failure);
            return null;
        } finally {
            if (LOCATOR.equals(name) && redefined == null) inst.removeTransformer(this);
        }
    }

    // SJH 的注册与删除已 synchronized(fileSystems)，按 URI 查询也要持有同一把锁。
    static byte[] guardProvider(byte[] bytes) {
        var node = read(bytes);
        if (!PROVIDER.equals(node.name)) return null;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("getFileSystem") || !m.desc.equals("(Ljava/net/URI;)Ljava/nio/file/FileSystem;")
                    || (m.access & ACC_STATIC) != 0 || !m.tryCatchBlocks.isEmpty()) continue;
            int reads = 0, returns = 0;
            AbstractInsnNode ret = null;
            for (var insn : m.instructions) {
                if (insn instanceof FieldInsnNode f && f.getOpcode() == GETFIELD && f.owner.equals(PROVIDER)
                        && f.name.equals("fileSystems") && f.desc.equals("Ljava/util/Map;")) reads++;
                if (insn.getOpcode() == ARETURN) {
                    ret = insn;
                    returns++;
                }
            }
            if (reads != 2 || returns != 1) return null;
            int lock = m.maxLocals++;
            var start = new LabelNode();
            var end = new LabelNode();
            var handler = new LabelNode();
            var enter = new InsnList();
            enter.add(new VarInsnNode(ALOAD, 0));
            enter.add(new FieldInsnNode(GETFIELD, PROVIDER, "fileSystems", "Ljava/util/Map;"));
            enter.add(new InsnNode(DUP));
            enter.add(new VarInsnNode(ASTORE, lock));
            enter.add(new InsnNode(MONITORENTER));
            enter.add(start);
            m.instructions.insert(enter);
            m.instructions.insertBefore(ret, end);
            m.instructions.insertBefore(ret, new VarInsnNode(ALOAD, lock));
            m.instructions.insertBefore(ret, new InsnNode(MONITOREXIT));
            m.instructions.add(handler);
            m.instructions.add(new VarInsnNode(ALOAD, lock));
            m.instructions.add(new InsnNode(MONITOREXIT));
            m.instructions.add(new InsnNode(ATHROW));
            m.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, null));
            return write(node);
        }
        return null;
    }

    static byte[] patchLocator(byte[] bytes) {
        var node = read(bytes);
        if (!LOCATOR.equals(node.name)) return null;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("scanMods") || !m.desc.equals("()Ljava/util/List;") || (m.access & ACC_STATIC) != 0) continue;
            var ops = java.util.Arrays.stream(m.instructions.toArray()).filter(i -> i.getOpcode() >= 0).toList();
            if (ops.size() != 7 || !(ops.get(1) instanceof MethodInsnNode scan)
                    || !scan.name.equals("scanCandidates") || !scan.desc.equals("()Ljava/util/stream/Stream;")
                    || !(ops.get(3) instanceof InvokeDynamicInsnNode factory)
                    || !factory.desc.equals("(L" + LOCATOR + ";)Ljava/util/function/Function;")
                    || !(ops.get(4) instanceof MethodInsnNode map) || !map.name.equals("map")
                    || !map.owner.equals("java/util/stream/Stream")
                    || !(ops.get(5) instanceof MethodInsnNode list) || !list.name.equals("toList")
                    || ops.get(6).getOpcode() != ARETURN) return null;

            // 此处栈上已有原始 Stream 和 Function。第三方 locator 和缺失钩子走原路径。
            var code = new MethodNode();
            Label original = new Label();
            int fn = m.maxLocals++, stream = m.maxLocals++, hook = m.maxLocals++;
            code.visitVarInsn(ASTORE, fn);
            code.visitVarInsn(ASTORE, stream);
            code.visitVarInsn(ALOAD, 0);
            code.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false);
            code.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Class", "getName", "()Ljava/lang/String;", false);
            code.visitLdcInsn(FOLDER);
            code.visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false);
            code.visitJumpInsn(IFEQ, original);
            code.visitMethodInsn(INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;", false);
            code.visitLdcInsn(ParallelDiscovery.KEY);
            code.visitMethodInsn(INVOKEVIRTUAL, "java/util/Properties", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
            code.visitVarInsn(ASTORE, hook);
            code.visitVarInsn(ALOAD, hook);
            code.visitTypeInsn(INSTANCEOF, "java/util/function/BiFunction");
            code.visitJumpInsn(IFEQ, original);
            code.visitVarInsn(ALOAD, hook);
            code.visitTypeInsn(CHECKCAST, "java/util/function/BiFunction");
            code.visitVarInsn(ALOAD, stream);
            code.visitVarInsn(ALOAD, fn);
            code.visitMethodInsn(INVOKEINTERFACE, "java/util/function/BiFunction", "apply",
                    "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", true);
            code.visitTypeInsn(CHECKCAST, "java/util/List");
            code.visitInsn(ARETURN);
            code.visitLabel(original);
            code.visitVarInsn(ALOAD, stream);
            code.visitVarInsn(ALOAD, fn);
            m.instructions.insertBefore(map, code.instructions);
            return write(node);
        }
        return null;
    }

    private static ClassNode read(byte[] bytes) {
        var node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static byte[] write(ClassNode node) {
        var writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        node.accept(writer);
        return writer.toByteArray();
    }
}
