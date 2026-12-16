package com.y271727uy.frmc.forgeturbo.profile;

import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.Set;
import static org.objectweb.asm.Opcodes.*;

/** Use only JDK types in the bridge; preserve existing frames and exception handlers. */
public final class StartupProfilerPatch implements ClassFileTransformer {
    private static final String FML = "net/minecraftforge/fml/";
    private static final String MOD = FML + "javafmlmod/FMLModContainer";
    private static final String QUEUE = FML + "DeferredWorkQueue";
    private static final String LOADER = FML + "ModLoader";
    private static final String RES = "net/minecraft/server/packs/resources/";
    private static final String RELOAD = RES + "SimpleReloadInstance";
    private static final String CONFIG = FML + "config/ModConfig";
    static final String TRACKER = FML + "config/ConfigTracker";
    static final Set<String> TARGETS = Set.of(MOD, QUEUE, LOADER, RELOAD, TRACKER);
    static final String NPC_IO = "de/markusbordihn/easynpc/io/";
    static final Set<String> OPTIONAL = Set.of(NPC_IO + "DataFileHandler", NPC_IO + "CustomSkinDataFiles");
    static boolean supports(String name) {
        if (TRACKER.equals(name)) return !"false".equalsIgnoreCase(System.getProperty("forgeturbo.fastConfigLoad"));
        return TARGETS.contains(name) || OPTIONAL.contains(name);
    }
    private final StartupProfiler profiler;

    StartupProfilerPatch(StartupProfiler profiler) { this.profiler = profiler; }

    @Override public byte[] transform(ClassLoader loader, String name, Class<?> redef, ProtectionDomain pd, byte[] bytes) {
        if (name == null || !supports(name)) return null;
        try {
            byte[] result = patch(bytes);
            profiler.coverage.add(result == null ? "unsupported: " + name : name);
            return result;
        } catch (Throwable t) {
            profiler.coverage.add("skipped: " + name + " " + t.getClass().getSimpleName());
            return null;
        }
    }

    static byte[] patch(byte[] bytes) {
        ClassNode c = new ClassNode();
        new ClassReader(bytes).accept(c, ClassReader.EXPAND_FRAMES);
        if (!supports(c.name)) return null;
        for (MethodNode m : c.methods) for (var i : m.instructions) {
            if (i instanceof LdcInsnNode ldc && StartupProfiler.KEY.equals(ldc.cst)) return null;
        }
        boolean changed = false;
        for (MethodNode m : c.methods) {
            if ((m.access & (ACC_NATIVE | ACC_ABSTRACT)) != 0) continue;
            if (RELOAD.equals(c.name) && m.name.equals("<init>")) {
                changed |= reload(m);
                continue;
            }
            if (TRACKER.equals(c.name) && m.name.equals("openConfig") && (m.access & ACC_STATIC) == 0
                    && m.desc.equals("(L" + CONFIG + ";Ljava/nio/file/Path;)V")) {
                changed |= profileConfig(m);
                continue;
            }
            InsnList entry = null;
            if ((m.access & ACC_STATIC) == 0) {
                if (MOD.equals(c.name) && m.name.equals("constructMod") && m.desc.equals("()V"))
                    entry = signal("construct", modId(false));
                if (MOD.equals(c.name) && m.name.equals("acceptEvent") && m.desc.equals("(Lnet/minecraftforge/eventbus/api/Event;)V"))
                    entry = signal("event", modId(false), local(1));
                if (QUEUE.equals(c.name) && m.name.equals("runTasks") && m.desc.equals("()V")) {
                    var stage = local(0);
                    boolean real = c.fields.stream().anyMatch(f -> f.name.equals("modLoadingStage") && f.desc.equals("L"+FML+"ModLoadingStage;"));
                    if (real) stage.add(new FieldInsnNode(GETFIELD,QUEUE,"modLoadingStage","L"+FML+"ModLoadingStage;"));
                    else { stage.clear(); stage.add(new LdcInsnNode("unknown")); }
                    entry = signal("queue wall", stage);
                }
                if (LOADER.equals(c.name) && m.name.equals("dispatchAndHandleError") && m.desc.startsWith("(L"+FML+"IModLoadingState;") && m.desc.endsWith(")V")) {
                    var state = local(1);
                    state.add(new MethodInsnNode(INVOKEINTERFACE,FML+"IModLoadingState","name","()Ljava/lang/String;",true));
                    entry = signal("phase wall",state);
                }
            } else if (OPTIONAL.contains(c.name) && m.desc.equals("()V")) {
                boolean handler = c.name.equals(NPC_IO + "DataFileHandler");
                if (handler ? m.name.equals("registerClientDataFiles") :
                        m.name.equals("registerCustomSkinData") || m.name.equals("registerTextureFiles")) {
                    var label = new InsnList();
                    label.add(new LdcInsnNode(m.name));
                    // Nested calls overlap. Keep each scope separate from the queue and its parent.
                    entry = signal("easy_npc inclusive " + m.name, label);
                }
            } else if (QUEUE.equals(c.name) && m.name.equals("lambda$makeRunnable$2")
                    && m.desc.equals("(L"+QUEUE+"$TaskInfo;Ljava/lang/RuntimeException;)V")) {
                entry = signal("task",modId(true));
            }
            if (entry != null) {
                instrument(m,entry);
                changed = true;
            }
        }
        if (!changed) return null;
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(writer);
        return writer.toByteArray();
    }

    // Only split the straight-line Forge 47.4.29 sequence. Autosaves during callbacks belong to that callback.
    private static boolean profileConfig(MethodNode method) {
        var calls = new java.util.ArrayList<MethodInsnNode>();
        if (!method.tryCatchBlocks.isEmpty()) return false;
        for (var insn : method.instructions) {
            if (insn instanceof JumpInsnNode || insn instanceof TableSwitchInsnNode || insn instanceof LookupSwitchInsnNode) return false;
            if (insn instanceof MethodInsnNode call && CONFIG.equals(call.owner)
                    && (call.name.equals("setConfigData") || call.name.equals("fireEvent") || call.name.equals("save"))) calls.add(call);
        }
        if (calls.size() != 3 || !calls.get(0).name.equals("setConfigData") || !calls.get(1).name.equals("fireEvent")
                || !calls.get(2).name.equals("save") || !calls.get(2).desc.equals("()V")) return false;
        // The first argument is the ModConfig. Split immediately before setConfigData (stack preserved),
        // then immediately after setConfigData and fireEvent. Do not alter any argument or result.
        method.instructions.insertBefore(calls.get(0), configBoundary("apply"));
        method.instructions.insert(calls.get(0), configBoundary("event"));
        method.instructions.insert(calls.get(1), configBoundary("save"));
        instrument(method, configStart("read"));
        return true;
    }

    private static InsnList configBoundary(String stage) {
        var list = signal("exit");
        list.add(configStart(stage));
        return list;
    }

    private static InsnList configStart(String stage) {
        var id = local(1);
        id.add(new MethodInsnNode(INVOKEVIRTUAL, CONFIG, "getModId", "()Ljava/lang/String;", false));
        return signal("config " + stage, id);
    }

    private static InsnList local(int slot) {
        var list = new InsnList(); list.add(new VarInsnNode(ALOAD,slot)); return list;
    }
    private static InsnList modId(boolean fromTask) {
        var list = local(0);
        if (fromTask) list.add(new FieldInsnNode(GETFIELD,QUEUE+"$TaskInfo","owner","L"+FML+"ModContainer;"));
        list.add(new MethodInsnNode(INVOKEVIRTUAL,FML+"ModContainer","getModId","()Ljava/lang/String;",false));
        return list;
    }

    // When the hook has been removed Function.identity returns the original arguments unchanged.
    private static InsnList signal(String op, InsnList... args) {
        var list = new InsnList();
        list.add(new MethodInsnNode(INVOKESTATIC,"java/lang/System","getProperties","()Ljava/util/Properties;",false));
        list.add(new LdcInsnNode(StartupProfiler.KEY));
        list.add(new MethodInsnNode(INVOKESTATIC,"java/util/function/Function","identity","()Ljava/util/function/Function;",true));
        list.add(new MethodInsnNode(INVOKEVIRTUAL,"java/util/Properties","getOrDefault","(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",false));
        list.add(new TypeInsnNode(CHECKCAST,"java/util/function/Function"));
        list.add(new LdcInsnNode(args.length+1));
        list.add(new TypeInsnNode(ANEWARRAY,"java/lang/Object"));
        for (int i=0;i<=args.length;i++) {
            list.add(new InsnNode(DUP)); list.add(new LdcInsnNode(i));
            if (i==0) list.add(new LdcInsnNode(op)); else list.add(args[i-1]);
            list.add(new InsnNode(AASTORE));
        }
        list.add(new MethodInsnNode(INVOKEINTERFACE,"java/util/function/Function","apply","(Ljava/lang/Object;)Ljava/lang/Object;",true));
        if (!op.equals("reload")) list.add(new InsnNode(POP));
        return list;
    }
    private static void instrument(MethodNode m, InsnList entry) {
        var begin = new LabelNode(); var end = new LabelNode();
        entry.add(begin); m.instructions.insert(entry);
        for (var i : m.instructions.toArray()) if (i.getOpcode()==RETURN) m.instructions.insertBefore(i,signal("exit"));
        m.instructions.add(end);
        m.instructions.add(new FrameNode(F_NEW,0,null,1,new Object[]{"java/lang/Throwable"}));
        m.instructions.add(signal("fail"));
        m.instructions.add(new InsnNode(ATHROW));
        m.tryCatchBlocks.add(new TryCatchBlockNode(begin,end,end,"java/lang/Throwable"));
    }
    private static InsnList element(int array,int index,String type) {
        var list = local(array); list.add(new LdcInsnNode(index)); list.add(new InsnNode(AALOAD));
        list.add(new TypeInsnNode(CHECKCAST,type)); return list;
    }
    private static boolean reload(MethodNode m) {
        String desc = "(L"+RES+"PreparableReloadListener$PreparationBarrier;L"+RES+"ResourceManager;L"+RES
                +"PreparableReloadListener;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;";
        for (var i:m.instructions.toArray()) {
            if (!(i instanceof MethodInsnNode call) || !call.owner.equals(RELOAD+"$StateFactory") || !call.desc.equals(desc)) continue;
            int first = m.maxLocals;
            m.maxLocals += 5;
            var before = new InsnList();
            for(int n=2;n>=0;n--) before.add(new VarInsnNode(ASTORE,first+n));
            var empty = new InsnList(); empty.add(new InsnNode(ACONST_NULL));
            before.add(signal("reload",local(first),local(first+1),local(first+2),empty));
            before.add(new TypeInsnNode(CHECKCAST,"[Ljava/lang/Object;"));
            before.add(new VarInsnNode(ASTORE,first+3));
            before.add(local(first));
            before.add(element(first+3,2,"java/util/concurrent/Executor"));
            before.add(element(first+3,3,"java/util/concurrent/Executor"));
            m.instructions.insertBefore(call,before);
            var after = new InsnList(); after.add(new InsnNode(DUP)); after.add(new VarInsnNode(ASTORE,first+4));
            after.add(signal("future",element(first+3,4,"java/lang/Object"),local(first+4)));
            m.instructions.insert(call,after);
            return true;
        }
        return false;
    }
}
