package com.y271727uy.frmc.forgeturbo.fmlloader;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.security.ProtectionDomain;

import static org.objectweb.asm.Opcodes.*;

public final class ScannerPatch implements ClassFileTransformer {
    static final String TARGET = "net/minecraftforge/fml/loading/moddiscovery/Scanner";
    private static final String MOD_FILE = "net/minecraftforge/fml/loading/moddiscovery/ModFile";
    private static final String SCAN_DATA = "net/minecraftforge/forgespi/language/ModFileScanData";
    private static final String FN = "java/util/function/Function";

    private final Instrumentation inst;
    private final ScanCache cache;

    private ScannerPatch(Instrumentation inst, ScanCache cache) {
        this.inst = inst;
        this.cache = cache;
    }

    public static void install(Instrumentation inst, Path gameDir) {
        if (gameDir == null) {
            ForgeTurboCore.log("scanCache: no game dir, skipped");
            return;
        }
        Path stateDir = gameDir.resolve(".forgeturbo");
        ScanCache cache = new ScanCache(inst, stateDir, true);
        ScannerPatch patch = new ScannerPatch(inst, cache);
        cache.onFinishCleanup = () -> {
            try {
                inst.removeTransformer(patch);
            } catch (RuntimeException ignored) {
            }
        };
        Hooks.register(ScanCache.KEY, cache);
        inst.addTransformer(patch, false);
        ForgeTurboCore.log("scanCache: installed (" + stateDir.resolve(ScanCache.CACHE_DIR) + ")");
    }

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain protectionDomain, byte[] bytes) {
        if (!TARGET.equals(className) || classBeingRedefined != null) {
            return null;
        }
        try {
            byte[] out = patch(bytes, loader);
            if (out == null) {
                ForgeTurboCore.log("scanCache: Scanner.scan() shape unrecognised, left untouched");
                cache.finish();
            } else {
                ForgeTurboCore.log("scanCache: patched Scanner.scan()");
            }
            return out;
        } catch (Throwable t) {
            ForgeTurboCore.log("scanCache: failed to patch Scanner, left untouched: " + t);
            cache.finish();
            return null;
        } finally {
            inst.removeTransformer(this);
        }
    }

    static byte[] patch(byte[] original, ClassLoader loader) {
        ClassReader reader = new ClassReader(original);
        if (!TARGET.equals(reader.getClassName())) {
            return null;
        }
        ClassNode cn = new ClassNode();
        reader.accept(cn, ClassReader.EXPAND_FRAMES);

        boolean hasFileField = false;
        for (FieldNode f : cn.fields) {
            if ("fileToScan".equals(f.name) && ("L" + MOD_FILE + ";").equals(f.desc) && (f.access & ACC_STATIC) == 0) {
                hasFileField = true;
                break;
            }
        }
        if (!hasFileField) {
            return null;
        }

        MethodNode scanMethod = null;
        for (MethodNode m : cn.methods) {
            if ("scan".equals(m.name) && ("()L" + SCAN_DATA + ";").equals(m.desc) && (m.access & ACC_STATIC) == 0) {
                scanMethod = m;
                break;
            }
        }
        if (scanMethod == null) {
            return null;
        }

        for (AbstractInsnNode insn : scanMethod.instructions) {
            if (insn instanceof LdcInsnNode ldc && ScanCache.KEY.equals(ldc.cst)) {
                return null;
            }
        }

        int resultSlot = -1;
        MethodInsnNode scanFileCall = null;
        boolean sawNewScanData = false;
        for (AbstractInsnNode insn : scanMethod.instructions) {
            if (insn instanceof TypeInsnNode t && t.getOpcode() == NEW && SCAN_DATA.equals(t.desc)) {
                sawNewScanData = true;
            } else if (sawNewScanData && resultSlot < 0 && insn instanceof VarInsnNode v && v.getOpcode() == ASTORE) {
                resultSlot = v.var;
            }
            if (insn instanceof MethodInsnNode call && call.getOpcode() == INVOKEVIRTUAL
                    && MOD_FILE.equals(call.owner) && "scanFile".equals(call.name)
                    && "(Ljava/util/function/Consumer;)V".equals(call.desc)) {
                if (scanFileCall != null) {
                    return null;
                }
                scanFileCall = call;
            }
        }
        if (resultSlot < 0 || scanFileCall == null) {
            return null;
        }

        int hookSlot = scanMethod.maxLocals++;
        int tokenSlot = scanMethod.maxLocals++;

        LabelNode notHooked = new LabelNode();
        LabelNode miss = new LabelNode();
        LabelNode doScan = new LabelNode();
        LabelNode afterScan = new LabelNode();

        InsnList before = new InsnList();
        before.add(new InsnNode(ACONST_NULL));
        before.add(new VarInsnNode(ASTORE, hookSlot));
        before.add(new InsnNode(ACONST_NULL));
        before.add(new VarInsnNode(ASTORE, tokenSlot));

        before.add(new MethodInsnNode(INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;", false));
        before.add(new LdcInsnNode(ScanCache.KEY));
        before.add(new MethodInsnNode(INVOKEVIRTUAL, "java/util/Properties", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
        before.add(new InsnNode(DUP));
        before.add(new TypeInsnNode(INSTANCEOF, FN));
        before.add(new JumpInsnNode(IFEQ, notHooked));

        before.add(new TypeInsnNode(CHECKCAST, FN));
        before.add(new InsnNode(DUP));
        before.add(new VarInsnNode(ASTORE, hookSlot));

        before.add(new InsnNode(ICONST_3));
        before.add(new TypeInsnNode(ANEWARRAY, "java/lang/Object"));
        before.add(new InsnNode(DUP));
        before.add(new InsnNode(ICONST_0));
        before.add(new LdcInsnNode("load"));
        before.add(new InsnNode(AASTORE));
        before.add(new InsnNode(DUP));
        before.add(new InsnNode(ICONST_1));
        before.add(new VarInsnNode(ALOAD, 0));
        before.add(new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, TARGET, "fileToScan", "L" + MOD_FILE + ";"));
        before.add(new InsnNode(AASTORE));
        before.add(new InsnNode(DUP));
        before.add(new InsnNode(ICONST_2));
        before.add(new VarInsnNode(ALOAD, resultSlot));
        before.add(new InsnNode(AASTORE));

        before.add(new MethodInsnNode(INVOKEINTERFACE, FN, "apply", "(Ljava/lang/Object;)Ljava/lang/Object;", true));
        before.add(new InsnNode(DUP));
        before.add(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "java/lang/Boolean", "TRUE", "Ljava/lang/Boolean;"));
        before.add(new JumpInsnNode(IF_ACMPNE, miss));

        before.add(new InsnNode(POP));
        before.add(new InsnNode(POP2));
        before.add(new JumpInsnNode(GOTO, afterScan));

        before.add(miss);
        before.add(new VarInsnNode(ASTORE, tokenSlot));
        before.add(new JumpInsnNode(GOTO, doScan));

        before.add(notHooked);
        before.add(new InsnNode(POP));
        before.add(doScan);

        InsnList after = new InsnList();
        after.add(new VarInsnNode(ALOAD, hookSlot));
        after.add(new JumpInsnNode(IFNULL, afterScan));
        after.add(new VarInsnNode(ALOAD, tokenSlot));
        after.add(new JumpInsnNode(IFNULL, afterScan));

        after.add(new VarInsnNode(ALOAD, hookSlot));
        after.add(new InsnNode(ICONST_3));
        after.add(new TypeInsnNode(ANEWARRAY, "java/lang/Object"));
        after.add(new InsnNode(DUP));
        after.add(new InsnNode(ICONST_0));
        after.add(new LdcInsnNode("store"));
        after.add(new InsnNode(AASTORE));
        after.add(new InsnNode(DUP));
        after.add(new InsnNode(ICONST_1));
        after.add(new VarInsnNode(ALOAD, tokenSlot));
        after.add(new InsnNode(AASTORE));
        after.add(new InsnNode(DUP));
        after.add(new InsnNode(ICONST_2));
        after.add(new VarInsnNode(ALOAD, resultSlot));
        after.add(new InsnNode(AASTORE));
        after.add(new MethodInsnNode(INVOKEINTERFACE, FN, "apply", "(Ljava/lang/Object;)Ljava/lang/Object;", true));
        after.add(new InsnNode(POP));
        after.add(afterScan);

        scanMethod.instructions.insertBefore(scanFileCall, before);
        scanMethod.instructions.insert(scanFileCall, after);

        ClassLoader resolveLoader = loader != null ? loader : ScannerPatch.class.getClassLoader();
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_FRAMES) {
            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                try {
                    Class<?> c1 = Class.forName(type1.replace('/', '.'), false, resolveLoader);
                    Class<?> c2 = Class.forName(type2.replace('/', '.'), false, resolveLoader);
                    if (c1.isAssignableFrom(c2)) {
                        return type1;
                    }
                    if (c2.isAssignableFrom(c1)) {
                        return type2;
                    }
                    if (c1.isInterface() || c2.isInterface()) {
                        return "java/lang/Object";
                    }
                    do {
                        c1 = c1.getSuperclass();
                    } while (c1 != null && !c1.isAssignableFrom(c2));
                    return c1 == null ? "java/lang/Object" : c1.getName().replace('.', '/');
                } catch (Throwable ignored) {
                    return "java/lang/Object";
                }
            }
        };
        cn.accept(writer);
        return writer.toByteArray();
    }
}
