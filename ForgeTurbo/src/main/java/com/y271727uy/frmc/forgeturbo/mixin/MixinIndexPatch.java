package com.y271727uy.frmc.forgeturbo.mixin;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import java.lang.instrument.*;
import java.security.ProtectionDomain;
import java.util.*;
import java.util.concurrent.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/** Mixin 0.8.5: narrow only the two config iterators, after checkSelect. */
public final class MixinIndexPatch implements ClassFileTransformer {
    static final String BASE = "org/spongepowered/asm/mixin/transformer/";
    static final String PROCESSOR = BASE + "MixinProcessor";
    static final String CONFIG = BASE + "MixinConfig";
    private final MixinTargetIndex index = new MixinTargetIndex();

    public static void install(Instrumentation inst) {
        var patch = new MixinIndexPatch();
        var hook = patch.index;
        if (System.getProperties().putIfAbsent(MixinTargetIndex.KEY, hook) != null) return;
        var timer = Executors.newSingleThreadScheduledExecutor(r -> {
            var thread = new Thread(r, "ForgeTurbo-MixinIndexExpiry");
            thread.setContextClassLoader(null);
            thread.setDaemon(true);
            return thread;
        });
        hook.cleanup = () -> { timer.shutdown(); inst.removeTransformer(patch); };
        try {
            boolean late = inst.isRetransformClassesSupported();
            inst.addTransformer(patch, late);
            timer.schedule(hook, 5, TimeUnit.MINUTES);
            if (late) for (Class<?> type : inst.getAllLoadedClasses()) {
                String name = type.getName().replace('.', '/');
                if ((CONFIG.equals(name) || PROCESSOR.equals(name)) && inst.isModifiableClass(type))
                    inst.retransformClasses(type);
            }
        } catch (Exception | LinkageError ex) {
            hook.run();
            throw new IllegalStateException(ex);
        }
    }

    @Override public byte[] transform(ClassLoader loader, String name, Class<?> redef, ProtectionDomain domain, byte[] bytes) {
        if (!PROCESSOR.equals(name) && !CONFIG.equals(name)) return null;
        try {
            byte[] out = patch(bytes);
            if (out == null) index.run();
            else if (CONFIG.equals(name)) index.support(loader);
            ForgeTurboCore.log("mixinTargetIndex " + (out == null ? "unsupported " : "patched ") + name);
            return out;
        } catch (RuntimeException | LinkageError ex) {
            index.run();
            return null;
        }
    }

    static byte[] patch(byte[] original) {
        ClassNode c = new ClassNode();
        new ClassReader(original).accept(c, 0);
        for (MethodNode m : c.methods) for (var insn : m.instructions)
            if (insn instanceof LdcInsnNode k && MixinTargetIndex.KEY.equals(k.cst)) return null;
        if (CONFIG.equals(c.name)) {
            MethodNode put = method(c,"mixinsFor","(Ljava/lang/String;)Ljava/util/List;");
            MethodNode remove = method(c,"removeMixin","(L" + BASE + "MixinInfo;)V");
            MethodNode packages = method(c,"packageMatch","(Ljava/lang/String;)Z");
            MethodNode targets = method(c,"hasMixinsFor","(Ljava/lang/String;)Z");
            if (put == null || remove == null || !calls(packages,"java/lang/String","startsWith")
                    || !calls(targets,"java/util/Map","containsKey")) return null;
            int writes = 0;
            for (var insn : put.instructions.toArray()) {
                if (insn instanceof MethodInsnNode call && call.owner.equals("java/util/Map") && call.name.equals("put")) {
                    put.instructions.insert(call, bridge(false, -1));
                    writes++;
                }
            }
            if (writes != 1) return null;
            remove.instructions.insert(bridge(false, -1));
        } else if (PROCESSOR.equals(c.name)) {
            MethodNode apply = method(c,"applyMixins","(Lorg/spongepowered/asm/mixin/MixinEnvironment;Ljava/lang/String;Lorg/objectweb/asm/tree/ClassNode;)Z");
            MethodNode select = method(c,"select","(Lorg/spongepowered/asm/mixin/MixinEnvironment;)V");
            MethodNode reload = method(c,"reload","(Ljava/lang/String;Lorg/objectweb/asm/tree/ClassNode;)Ljava/util/List;");
            if (apply == null || select == null || reload == null || (apply.access & ACC_SYNCHRONIZED) == 0) return null;
            int locked = -1;
            boolean selected = false;
            List<FieldInsnNode> sites = new ArrayList<>();
            List<String> tests = new ArrayList<>();
            for (var insn : apply.instructions) {
                if (insn instanceof MethodInsnNode call) {
                    if (call.owner.equals("org/spongepowered/asm/util/ReEntranceLock") && call.name.equals("check")
                            && call.getNext() instanceof VarInsnNode v && v.getOpcode() == ISTORE) locked = v.var;
                    if (call.owner.equals(PROCESSOR) && call.name.equals("checkSelect")) selected = true;
                    if (call.owner.equals(CONFIG) && (call.name.equals("packageMatch") || call.name.equals("hasMixinsFor"))) {
                        if (sites.size() != tests.size()+1 || !(call.getPrevious() instanceof VarInsnNode v) || v.var != 2) return null;
                        tests.add(call.name);
                    }
                }
                if (insn instanceof FieldInsnNode f && f.owner.equals(PROCESSOR) && f.name.equals("configs")) {
                    if (!selected || f.getOpcode()!=GETFIELD || !f.desc.equals("Ljava/util/List;")
                            || !(f.getNext() instanceof MethodInsnNode it) || !it.name.equals("iterator")) return null;
                    sites.add(f);
                }
            }
            if (locked < 0 || sites.size()!=2 || !tests.equals(List.of("packageMatch","hasMixinsFor"))) return null;
            apply.instructions.insert(sites.get(0),bridge(true,locked));
            apply.instructions.insert(sites.get(1),bridge(false,locked));
            for (var m : List.of(select,reload)) {
                m.instructions.insert(bridge(false,-1));
                for (var insn : m.instructions.toArray()) if (insn.getOpcode()==RETURN || insn.getOpcode()==ARETURN)
                    m.instructions.insertBefore(insn,bridge(false,-1));
            }
        } else return null;
        // Mixin 0.8.5 ships v50 classes. The injected invokestatic Function.identity
        // uses an InterfaceMethodref, which the JVM accepts only from class version 52.
        if (c.version < V1_8) c.version = V1_8;
        var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(writer);
        return writer.toByteArray();
    }

    private static MethodNode method(ClassNode c,String name,String desc) {
        return c.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).findFirst().orElse(null);
    }
    private static boolean calls(MethodNode m,String owner,String name) {
        if (m != null) for (var i : m.instructions)
            if (i instanceof MethodInsnNode call && call.owner.equals(owner) && call.name.equals(name)) return true;
        return false;
    }

    // Identity fallback keeps the list at args[0]. No new locals, frames or game-visible helper classes.
    private static InsnList bridge(boolean packages, int locked) {
        boolean query = locked >= 0;
        InsnList b = new InsnList();
        b.add(new LdcInsnNode(query ? 5 : 0));
        b.add(new TypeInsnNode(ANEWARRAY,"java/lang/Object"));
        if (query) {
            // list, array -> array, array, index, list
            b.add(new InsnNode(DUP_X1)); b.add(new InsnNode(SWAP));
            b.add(new InsnNode(ICONST_0)); b.add(new InsnNode(SWAP)); b.add(new InsnNode(AASTORE));
            for (int i = 1; i <= 4; i++) {
                b.add(new InsnNode(DUP)); b.add(new LdcInsnNode(i));
                if (i <= 2) b.add(new VarInsnNode(ALOAD,i == 1 ? 0 : 2));
                else {
                    if (i == 3) b.add(new InsnNode(packages ? ICONST_1 : ICONST_0));
                    else b.add(new VarInsnNode(ILOAD,locked));
                    b.add(new MethodInsnNode(INVOKESTATIC,"java/lang/Boolean","valueOf","(Z)Ljava/lang/Boolean;",false));
                }
                b.add(new InsnNode(AASTORE));
            }
        }
        b.add(new MethodInsnNode(INVOKESTATIC,"java/lang/System","getProperties","()Ljava/util/Properties;",false));
        b.add(new LdcInsnNode(MixinTargetIndex.KEY));
        b.add(new MethodInsnNode(INVOKESTATIC,"java/util/function/Function","identity","()Ljava/util/function/Function;",true));
        b.add(new MethodInsnNode(INVOKEVIRTUAL,"java/util/Properties","getOrDefault","(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",false));
        b.add(new TypeInsnNode(CHECKCAST,"java/util/function/Function")); b.add(new InsnNode(SWAP));
        b.add(new MethodInsnNode(INVOKEINTERFACE,"java/util/function/Function","apply","(Ljava/lang/Object;)Ljava/lang/Object;",true));
        if (query) {
            b.add(new TypeInsnNode(CHECKCAST,"[Ljava/lang/Object;")); b.add(new InsnNode(ICONST_0));
            b.add(new InsnNode(AALOAD)); b.add(new TypeInsnNode(CHECKCAST,"java/util/List"));
        } else b.add(new InsnNode(POP));
        return b;
    }
}
