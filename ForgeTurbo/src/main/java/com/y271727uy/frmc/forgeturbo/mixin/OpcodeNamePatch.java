package com.y271727uy.frmc.forgeturbo.mixin;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.List;

/**
 * Mixin 0.8.x 的 {@code MixinPreProcessorStandard.transform} 对每个 mixin 方法的每条指令都调用
 * {@code Bytecode.getOpcodeName(int)}，只为给 ActivityStack 起名；而它每次都反射遍历 ASM {@code Opcodes} 的全部字段，
 * 启动时累计 1 秒以上。
 * <p>
 * 这里在 {@code getOpcodeName(I)} 开头插一个 lookupswitch：表是在改写时按原算法（从 UNINITIALIZED_THIS 之后、
 * 第一个值相等的 int 字段）对 Bytecode 所在加载器看到的同一个 {@code Opcodes} 类算出来的，所以结果完全相同。
 * 表里没有的值（含 &lt; 1 的伪指令）照走原方法。只改方法体，不加成员，attach 模式下也能 retransform；没有钩子。
 */
public final class OpcodeNamePatch implements ClassFileTransformer {
    static final String TARGET = "org/spongepowered/asm/util/Bytecode";
    static final String TARGET_DOTTED = "org.spongepowered.asm.util.Bytecode";
    private static final String METHOD = "getOpcodeName";
    private static final String DESC = "(I)Ljava/lang/String;";
    /** 原实现：{@code getOpcodeName(opcode, "UNINITIALIZED_THIS", 1)}。 */
    private static final String START_FIELD = "UNINITIALIZED_THIS";
    private static final int MIN = 1;
    private static final String OPCODES = "org.objectweb.asm.Opcodes";

    private final Instrumentation inst;
    private volatile boolean done;

    private OpcodeNamePatch(Instrumentation inst) {
        this.inst = inst;
    }

    public static void install(Instrumentation inst, boolean premain) throws Exception {
        OpcodeNamePatch patch = new OpcodeNamePatch(inst);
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
            Class<?> opcodes = Class.forName(OPCODES, false, loader);
            byte[] patched = patch(classfileBuffer, opcodeNames(opcodes));
            ForgeTurboCore.log(patched != null
                    ? "patched Mixin Bytecode.getOpcodeName"
                    : "Mixin Bytecode.getOpcodeName shape not recognised, left untouched");
            if (patched != null) {
                done = true;
                inst.removeTransformer(this);
            }
            return patched;
        } catch (Throwable t) {
            ForgeTurboCore.log("failed to patch Mixin Bytecode.getOpcodeName, left untouched: " + t);
            return null;
        }
    }

    /**
     * 按 Mixin 原算法算出每个值的名字：从名为 UNINITIALIZED_THIS 的字段起（含），第一个 int 类型、值等于 opcode 的字段名。
     * 下标是 opcode，只算 0..255，未命中为 null。
     */
    static String[] opcodeNames(Class<?> opcodes) throws IllegalAccessException {
        Field[] fields = opcodes.getDeclaredFields();
        String[] names = new String[256];
        for (int opcode = MIN; opcode < names.length; opcode++) {
            boolean found = false;
            for (Field field : fields) {
                if (!found && !field.getName().equals(START_FIELD)) {
                    continue;
                }
                found = true;
                if (field.getType() == int.class && field.getInt(null) == opcode) {
                    names[opcode] = field.getName();
                    break;
                }
            }
        }
        return names;
    }

    /** @return 改写后的字节；找不到方法或表为空时返回 null（不改） */
    public static byte[] patch(byte[] original, String[] names) {
        List<Integer> keys = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            if (names[i] != null) {
                keys.add(i);
            }
        }
        if (keys.isEmpty()) {
            return null;
        }
        ClassReader reader = new ClassReader(original);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        boolean[] found = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                if (!METHOD.equals(name) || !DESC.equals(descriptor) || (access & Opcodes.ACC_STATIC) == 0) {
                    return mv;
                }
                found[0] = true;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        emitLookup(this, keys, names);
                    }
                };
            }
        }, ClassReader.EXPAND_FRAMES);
        return found[0] ? writer.toByteArray() : null;
    }

    private static void emitLookup(MethodVisitor mv, List<Integer> keys, String[] names) {
        Object[] locals = {Opcodes.INTEGER};
        int[] keyArray = new int[keys.size()];
        Label[] labels = new Label[keys.size()];
        for (int i = 0; i < keyArray.length; i++) {
            keyArray[i] = keys.get(i);
            labels[i] = new Label();
        }
        Label proceed = new Label();
        mv.visitVarInsn(Opcodes.ILOAD, 0);
        mv.visitLookupSwitchInsn(proceed, keyArray, labels);
        for (int i = 0; i < keyArray.length; i++) {
            mv.visitLabel(labels[i]);
            mv.visitFrame(Opcodes.F_NEW, 1, locals, 0, new Object[0]);
            mv.visitLdcInsn(names[keyArray[i]]);
            mv.visitInsn(Opcodes.ARETURN);
        }
        mv.visitLabel(proceed);
        mv.visitFrame(Opcodes.F_NEW, 1, locals, 0, new Object[0]);
        // 隔开：原方法第一条指令若也有帧，不能和上面的帧落在同一偏移
        mv.visitInsn(Opcodes.NOP);
    }
}
