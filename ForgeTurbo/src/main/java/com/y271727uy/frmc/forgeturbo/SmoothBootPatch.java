package com.y271727uy.frmc.forgeturbo;

import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.Set;
import static org.objectweb.asm.Opcodes.*;

/** Applies the snapshot at the creation sites; no game types cross the agent loader boundary. */
final class SmoothBootPatch implements ClassFileTransformer {
    static final String MOD = "net/minecraftforge/fml/ModWorkManager";
    static final String RELOAD = "org/embeddedt/modernfix/resources/ReloadExecutor";
    static final String UTIL = "net/minecraft/Util";
    static final String CLIENT = "net/minecraft/client/Minecraft";
    static final String SERVER = "net/minecraft/client/server/IntegratedServer";
    static final Set<String> TARGETS = Set.of(MOD, RELOAD, UTIL, CLIENT, SERVER,
            "net/minecraft/client/main/Main", "net/minecraft/server/Main");
    private final SmoothBootSettings config;

    SmoothBootPatch(SmoothBootSettings config) { this.config = config; }

    static void install(Instrumentation inst) {
        var settings = SmoothBootSettings.load(ForgeTurboCore.gameDir(), System.getProperties(), ForgeTurboCore::log);
        ForgeTurboCore.log("SmoothBoot requested (0 = inherit): " + settings);
        var patch = new SmoothBootPatch(settings);
        boolean canRetry = inst.isRetransformClassesSupported();
        inst.addTransformer(patch, canRetry);
        for (Class<?> type : inst.getAllLoadedClasses()) {
            if (!TARGETS.contains(type.getName().replace('.', '/'))) continue;
            ForgeTurboCore.log("SmoothBoot: already loaded " + type.getName() + "; existing pools unchanged");
            if (canRetry && inst.isModifiableClass(type)) {
                try { inst.retransformClasses(type); }
                catch (Exception | LinkageError ex) { ForgeTurboCore.log("SmoothBoot: skipped " + type + ": " + ex); }
            }
        }
    }

    @Override public byte[] transform(ClassLoader loader, String name, Class<?> redef, ProtectionDomain domain, byte[] bytes) {
        if (name == null || !TARGETS.contains(name)) return null;
        try {
            byte[] result = patch(bytes);
            ForgeTurboCore.log("SmoothBoot: " + name + (result == null ? " unchanged (inherit or unsupported shape)" : " patched"));
            return result;
        } catch (RuntimeException | LinkageError ex) {
            ForgeTurboCore.log("SmoothBoot: skipped " + name + ": " + ex);
            return null;
        }
    }

    byte[] patch(byte[] bytes) {
        ClassNode c = new ClassNode();
        new ClassReader(bytes).accept(c, 0);
        if (!TARGETS.contains(c.name)) return null;
        boolean changed = false;
        for (MethodNode m : c.methods) {
            boolean stat = (m.access & ACC_STATIC) != 0;
            if ((m.access & (ACC_ABSTRACT | ACC_NATIVE)) != 0) continue;
            if (c.name.endsWith("/Main") && stat && m.name.equals("main") && m.desc.equals("([Ljava/lang/String;)V")) {
                changed |= currentPriority(m, config.game());
            } else if (SERVER.equals(c.name) && !stat && m.desc.equals("()Z") && named(m,"initServer","m_7038_")) {
                changed |= currentPriority(m, config.integrated());
            } else if (CLIENT.equals(c.name) && !stat && m.desc.equals("()V") && named(m,"run","m_91374_")) {
                if (config.game() == 0) continue;
                for (var i : m.instructions.toArray()) {
                    if (call(i,"java/lang/Thread","setPriority","(I)V") && i.getPrevious() instanceof IntInsnNode n && n.operand == 10) {
                        n.operand = config.game(); changed = true;
                    }
                }
            } else if (MOD.equals(c.name) && stat && m.name.equals("parallelExecutor") && m.desc.equals("()Ljava/util/concurrent/Executor;")) {
                changed |= cap(m,"net/minecraftforge/fml/loading/FMLConfig","getIntConfigValue","(Lnet/minecraftforge/fml/loading/FMLConfig$ConfigValue;)I",config.modCount());
            } else if (RELOAD.equals(c.name) && stat && m.name.equals("createCustomResourceReloadExecutor") && m.desc.equals("()Ljava/util/concurrent/ExecutorService;")) {
                changed |= cap(m,"java/util/concurrent/ForkJoinPool","getCommonPoolParallelism","()I",config.reloadCount());
            } else if (MOD.equals(c.name) && stat && m.name.equals("newForkJoinWorkerThread") && m.desc.equals("(Ljava/util/concurrent/ForkJoinPool;)Ljava/util/concurrent/ForkJoinWorkerThread;")) {
                changed |= workerPriority(m,config.mod());
            } else if (RELOAD.equals(c.name) && stat && m.name.startsWith("lambda$createCustomResourceReloadExecutor$") && m.desc.endsWith("Ljava/util/concurrent/ForkJoinPool;)Ljava/util/concurrent/ForkJoinWorkerThread;")) {
                changed |= workerPriority(m,config.reload());
            } else if (UTIL.equals(c.name) && stat) {
                if (m.name.contains("adjustPriorityOfThreadFactory") && m.desc.endsWith("Ljava/util/concurrent/ForkJoinPool;)Ljava/util/concurrent/ForkJoinWorkerThread;")) {
                    changed |= workerPriority(m,config.main());
                }
                if (named(m,"makeExecutor","m_137477_") && m.desc.equals("(Ljava/lang/String;)Ljava/util/concurrent/ExecutorService;")) {
                    for (var i : m.instructions.toArray()) {
                        if (call(i,"net/minecraft/util/Mth","m_14045_","(III)I") || call(i,"net/minecraft/util/Mth","clamp","(III)I")) {
                            changed |= namedPool(m,i,config.mainCount(),config.bootstrapCount(),false);
                        }
                    }
                }
                if ((m.access & ACC_SYNTHETIC) != 0 && m.desc.equals("(Ljava/lang/Runnable;)Ljava/lang/Thread;")) changed |= workerPriority(m,config.io());
                if ((m.access & ACC_SYNTHETIC) != 0 && m.desc.equals("(Ljava/lang/String;Ljava/util/concurrent/ForkJoinPool;)Ljava/util/concurrent/ForkJoinWorkerThread;")) {
                    for (var i : m.instructions.toArray()) if (i.getOpcode() == ARETURN) {
                        changed |= namedPool(m,i,config.main(),config.bootstrap(),true);
                    }
                }
            }
        }
        if (!changed) return null;
        var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(writer);
        return writer.toByteArray();
    }

    // Select by the original pool name without introducing branches or changing stack frames.
    private static boolean namedPool(MethodNode m, AbstractInsnNode site, int main, int bootstrap, boolean worker) {
        if (main == 0 && bootstrap == 0) return false;
        InsnList list = new InsnList();
        if (worker) {
            list.add(new InsnNode(DUP));
            list.add(new InsnNode(DUP));
            list.add(new MethodInsnNode(INVOKEVIRTUAL,"java/lang/Thread","getPriority","()I",false));
        }
        // current + (desired - current) * matches. A missing option keeps the original value.
        for (String key : new String[]{"Main", "Bootstrap"}) {
            int desired = key.equals("Main") ? main : bootstrap;
            if (desired == 0) continue;
            list.add(new InsnNode(DUP));
            list.add(new LdcInsnNode(desired));
            list.add(new InsnNode(SWAP));
            list.add(new InsnNode(ISUB));
            list.add(new LdcInsnNode(key));
            list.add(new VarInsnNode(ALOAD,0));
            list.add(new MethodInsnNode(INVOKEVIRTUAL,"java/lang/String","equals","(Ljava/lang/Object;)Z",false));
            list.add(new InsnNode(IMUL));
            list.add(new InsnNode(IADD));
        }
        if (worker) {
            list.add(new MethodInsnNode(INVOKEVIRTUAL,"java/lang/Thread","setPriority","(I)V",false));
            m.instructions.insertBefore(site,list);
        } else {
            list.insert(new InsnNode(DUP));
            list.add(new MethodInsnNode(INVOKESTATIC,"java/lang/Math","min","(II)I",false));
            m.instructions.insert(site,list);
        }
        return true;
    }

    private static boolean named(MethodNode m,String dev,String prod) { return dev.equals(m.name) || prod.equals(m.name); }
    private static boolean call(AbstractInsnNode i,String owner,String name,String desc) {
        return i instanceof MethodInsnNode n && owner.equals(n.owner) && name.equals(n.name) && desc.equals(n.desc);
    }
    private static boolean cap(MethodNode m,String owner,String name,String desc,int max) {
        if (max == 0) return false;
        for (var i : m.instructions.toArray()) if (i.getOpcode() == INVOKESTATIC && call(i,owner,name,desc)) {
            InsnList list = new InsnList();
            list.add(new LdcInsnNode(max));
            list.add(new MethodInsnNode(INVOKESTATIC,"java/lang/Math","min","(II)I",false));
            m.instructions.insert(i,list);
            return true;
        }
        return false;
    }
    private static boolean workerPriority(MethodNode m,int value) {
        if (value == 0) return false;
        boolean changed = false;
        for (var i : m.instructions.toArray()) if (i.getOpcode() == ARETURN && i.getPrevious() instanceof VarInsnNode v && v.getOpcode()==ALOAD) {
            InsnList list = new InsnList();
            list.add(new InsnNode(DUP));
            priority(list,value);
            m.instructions.insertBefore(i,list);
            changed = true;
        }
        return changed;
    }
    private static boolean currentPriority(MethodNode m,int value) {
        if (value == 0) return false;
        InsnList list = new InsnList();
        list.add(new MethodInsnNode(INVOKESTATIC,"java/lang/Thread","currentThread","()Ljava/lang/Thread;",false));
        priority(list,value);
        m.instructions.insert(list);
        return true;
    }
    private static void priority(InsnList list,int value) {
        list.add(new LdcInsnNode(value));
        list.add(new MethodInsnNode(INVOKEVIRTUAL,"java/lang/Thread","setPriority","(I)V",false));
    }
}
