package com.y271727uy.frmc.forgeturbo.jdk;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;

/**
 * JDK 17/21 的 {@code java.lang.module.Resolver.makeGraph} 在传播 "requires transitive" 时，
 * 对每个自动模块也要遍历它读的全部模块、再遍历每个自动模块的 transitive 集合，模块数 N 时是 N³，
 * 而且自动模块第一轮会把自己加进自己的 reads，导致再跑一整轮。Forge 整合包几百个自动模块，GAME 层要 1 秒多。
 * JDK 22+ 已在上游改为跳过自动模块（它本来就读所有模块，没有可传播的）。
 * <p>
 * 这里不改循环本身，只在两处插入无分支的调用（不改任何栈帧）：
 * <ul>
 *   <li>循环前（{@code toAdd} 建好之后）：{@code hookOrNewHashMap.put(g1, g2)}，由 {@link ModuleGraphHook}
 *       把可证明不会再变化的自动模块的 reads 先补齐（含 JDK 21 原本会加的“读自己”），再暂时换成空集，循环就跳过它们；</li>
 *   <li>{@code return g1} 前：{@code hookOrNewHashMap.remove(g1)}，把 reads 放回去。</li>
 * </ul>
 * 钩子不在时用一个临时 HashMap 代替，put/remove 无副作用，等于原逻辑。结果与原实现逐项相同。
 */
public final class ModuleGraphPatch implements ClassFileTransformer {
    static final String TARGET = "java/lang/module/Resolver";
    static final String TARGET_DOTTED = "java.lang.module.Resolver";
    private static final String METHOD = "makeGraph";
    private static final String DESC = "(Ljava/lang/module/Configuration;)Ljava/util/Map;";
    private static final String MAP = "java/util/Map";

    private final Instrumentation inst;
    private volatile boolean done;

    private ModuleGraphPatch(Instrumentation inst) {
        this.inst = inst;
    }

    public static void install(Instrumentation inst) throws Exception {
        ModuleGraphHook.registerHook();
        ModuleGraphPatch patch = new ModuleGraphPatch(inst);
        inst.addTransformer(patch, true);
        for (Class<?> c : inst.getAllLoadedClasses()) {
            if (TARGET_DOTTED.equals(c.getName()) && c.getClassLoader() == null && inst.isModifiableClass(c)) {
                inst.retransformClasses(c);
            }
        }
    }

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain protectionDomain, byte[] classfileBuffer) {
        if (done || loader != null || !TARGET.equals(className)) {
            return null;
        }
        try {
            byte[] patched = patch(classfileBuffer, ModuleGraphHook.HOOK_KEY);
            ForgeTurboCore.log(patched != null
                    ? "patched java.lang.module.Resolver.makeGraph"
                    : "Resolver.makeGraph shape not recognised (already fixed in this JDK?), left untouched");
            done = true;
            inst.removeTransformer(this);
            if (patched == null) {
                ModuleGraphHook.unregisterHook();
            }
            return patched;
        } catch (Throwable t) {
            ForgeTurboCore.log("failed to patch Resolver.makeGraph, left untouched: " + t);
            return null;
        }
    }

    /** @return 改写后的字节；形状不符（例如 JDK 22+ 已修复，循环里不再遍历 {@code g1.values()}）时返回 null */
    public static byte[] patch(byte[] original, String hookKey) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        MethodNode method = null;
        for (MethodNode m : node.methods) {
            if (METHOD.equals(m.name) && DESC.equals(m.desc)) {
                method = m;
            }
        }
        if (method == null) {
            return null;
        }
        InsnList code = method.instructions;

        // toAdd = new ArrayList<>()：方法体里唯一的 NEW ArrayList（流操作都在 lambda 方法里）
        VarInsnNode toAddStore = null;
        int arrayLists = 0;
        for (AbstractInsnNode insn = code.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.NEW && "java/util/ArrayList".equals(((TypeInsnNode) insn).desc)) {
                arrayLists++;
                // NEW, DUP, INVOKESPECIAL <init>, ASTORE
                AbstractInsnNode store = next(next(next(insn)));
                if (store != null && store.getOpcode() == Opcodes.ASTORE) {
                    toAddStore = (VarInsnNode) store;
                }
            }
        }
        if (arrayLists != 1 || toAddStore == null) {
            return null;
        }

        // 其前最后两个 Map.put 依次是 g1.put(m1, reads)、g2.put(m1, requiresTransitive)
        int[] receivers = new int[2];
        int found = 0;
        for (AbstractInsnNode insn = toAddStore.getPrevious(); insn != null && found < 2; insn = insn.getPrevious()) {
            if (isMapCall(insn, "put")) {
                AbstractInsnNode recv = prev(prev(prev(insn)));
                if (recv == null || recv.getOpcode() != Opcodes.ALOAD) {
                    return null;
                }
                receivers[1 - found] = ((VarInsnNode) recv).var;
                found++;
            }
        }
        if (found != 2) {
            return null;
        }
        int g1 = receivers[0];
        int g2 = receivers[1];

        // 循环形状：之后紧接 ... ALOAD g1; Map.values()（JDK 22+ 改成 entrySet 并自行跳过，不再改）
        boolean loopOverValues = false;
        for (AbstractInsnNode insn = toAddStore.getNext(); insn != null; insn = insn.getNext()) {
            if (isMapCall(insn, "values")) {
                AbstractInsnNode recv = prev(insn);
                loopOverValues = recv != null && recv.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) recv).var == g1;
                break;
            }
            if (isMapCall(insn, "entrySet")) {
                break;
            }
        }
        if (!loopOverValues) {
            return null;
        }

        int returns = 0;
        for (AbstractInsnNode insn = code.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                returns++;
                AbstractInsnNode load = prev(insn);
                if (load == null || load.getOpcode() != Opcodes.ALOAD || ((VarInsnNode) load).var != g1) {
                    return null;
                }
            }
        }
        if (returns == 0) {
            return null;
        }

        code.insert(toAddStore, hookCall(hookKey, "put", g1, g2));
        for (AbstractInsnNode insn = code.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                code.insertBefore(insn, hookCall(hookKey, "remove", g1, -1));
            }
        }

        // 不加分支、不改局部变量，原有栈帧照抄即可；只需重算 max stack
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** {@code ((Map) Objects.requireNonNullElse(System.getProperties().get(key), new HashMap())).put(g1, g2)} 或 {@code .remove(g1)}，结果丢弃。 */
    private static InsnList hookCall(String key, String op, int g1, int g2) {
        InsnList l = new InsnList();
        l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;", false));
        l.add(new LdcInsnNode(key));
        l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/util/Properties", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
        l.add(new TypeInsnNode(Opcodes.NEW, "java/util/HashMap"));
        l.add(new InsnNode(Opcodes.DUP));
        l.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/util/HashMap", "<init>", "()V", false));
        l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/util/Objects", "requireNonNullElse",
                "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
        l.add(new TypeInsnNode(Opcodes.CHECKCAST, MAP));
        l.add(new VarInsnNode(Opcodes.ALOAD, g1));
        if ("put".equals(op)) {
            l.add(new VarInsnNode(Opcodes.ALOAD, g2));
            l.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, MAP, "put", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", true));
        } else {
            l.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, MAP, "remove", "(Ljava/lang/Object;)Ljava/lang/Object;", true));
        }
        l.add(new InsnNode(Opcodes.POP));
        return l;
    }

    private static boolean isMapCall(AbstractInsnNode insn, String name) {
        return insn.getOpcode() == Opcodes.INVOKEINTERFACE
                && MAP.equals(((MethodInsnNode) insn).owner)
                && name.equals(((MethodInsnNode) insn).name);
    }

    /** 跳过标签、行号、帧这类伪指令 */
    private static AbstractInsnNode next(AbstractInsnNode insn) {
        for (AbstractInsnNode n = insn.getNext(); n != null; n = n.getNext()) {
            if (n.getOpcode() >= 0) {
                return n;
            }
        }
        return null;
    }

    private static AbstractInsnNode prev(AbstractInsnNode insn) {
        for (AbstractInsnNode n = insn.getPrevious(); n != null; n = n.getPrevious()) {
            if (n.getOpcode() >= 0) {
                return n;
            }
        }
        return null;
    }
}
